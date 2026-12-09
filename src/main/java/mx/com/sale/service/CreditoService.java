package mx.com.sale.service;

import lombok.RequiredArgsConstructor;
import mx.com.sale.model.Abono;
import mx.com.sale.model.Cliente;
import mx.com.sale.model.Venta;
import mx.com.sale.repository.AbonoRepository;
import mx.com.sale.repository.ClienteRepository;
import mx.com.sale.repository.VentaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CreditoService {

    final ClienteRepository repo;
    final VentaRepository   ventaRepo;
    final AbonoRepository   abonoRepo;
    final ClienteService    clientes;
    final AuditService      audit;

    public boolean esCredito(Venta v) {
        return v != null && "CREDITO".equals(v.getTipoPago());
    }

    /**
     * Completa los datos de crédito de la venta. El saldo del cliente se
     * recalcula después de guardar la venta.
     */
    public void preparar(Venta v) {
        if (v.getClienteId() == null || v.getClienteId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Selecciona un cliente para la venta a crédito");
        }
        Cliente c = clientes.get(v.getClienteId());
        if (!c.isActivo()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El cliente está inactivo");
        }

        double anticipo = v.getMontoPagado() == null ? 0 : v.getMontoPagado();
        if (anticipo < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El anticipo no puede ser negativo");
        }
        if (anticipo - v.getTotal() > 0.009) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El anticipo no puede ser mayor al total");
        }
        double cargo = ClienteService.redondear(v.getTotal() - anticipo);
        if (cargo <= 0.009) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La venta no deja saldo. Cóbrala en efectivo");
        }

        double saldo = ventaRepo.saldoDeCliente(c.getId());
        if (c.getLimiteCredito() > 0 && saldo + cargo - c.getLimiteCredito() > 0.009) {
            double disponible = Math.max(0, ClienteService.redondear(c.getLimiteCredito() - saldo));
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El crédito excede el límite. Disponible: $" + String.format("%.2f", disponible));
        }

        v.setTipoPago("CREDITO");
        v.setClienteId(c.getId());
        v.setClienteNombre(c.getNombre());
        v.setMontoPagado(ClienteService.redondear(anticipo));
        v.setSaldoPendiente(cargo);
        v.setCambio(0d);
    }

    @Transactional
    public Abono abonar(String clienteId, double monto, String ventaId, String nota, String usuario) {
        if (monto <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El abono debe ser mayor a cero");
        }
        Cliente c = clientes.get(clienteId);
        monto = ClienteService.redondear(monto);

        List<Venta> abiertas;
        if (ventaId != null && !ventaId.isBlank()) {
            Venta venta = ventaRepo.findById(ventaId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venta no encontrada"));
            boolean apartado = "APARTADO".equals(venta.getTipoPago()) && "APARTADO".equals(venta.getEstado());
            if (!clienteId.equals(venta.getClienteId()) || venta.isCancelada() || (!esCredito(venta) && !apartado)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Esa venta no tiene saldo pendiente de este cliente");
            }
            double pendiente = venta.getSaldoPendiente() == null ? 0 : venta.getSaldoPendiente();
            if (monto - pendiente > 0.009) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El abono supera el saldo de esa venta");
            }
            abiertas = List.of(venta);
        } else {
            double saldo = ventaRepo.saldoDeCliente(clienteId);
            if (monto - saldo > 0.009) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El abono es mayor al saldo del cliente");
            }
            abiertas = ventaRepo
                    .findByClienteIdAndCanceladaFalseAndTipoPagoAndSaldoPendienteGreaterThanOrderByFechaAsc(
                            clienteId, "CREDITO", 0);
            ventaId = null;
        }

        double restante = monto;
        for (Venta venta : abiertas) {
            if (restante <= 0.009) break;
            double pendiente = venta.getSaldoPendiente() == null ? 0 : venta.getSaldoPendiente();
            double aplicar = Math.min(restante, pendiente);
            venta.setSaldoPendiente(ClienteService.redondear(pendiente - aplicar));
            if ("APARTADO".equals(venta.getTipoPago()) && venta.getSaldoPendiente() <= 0.009) {
                venta.setEstado("CERRADA");
                venta.setFechaLiquidacion(LocalDateTime.now());
            }
            ventaRepo.save(venta);
            restante = ClienteService.redondear(restante - aplicar);
        }

        Abono abono = new Abono();
        abono.setClienteId(c.getId());
        abono.setVentaId(ventaId);
        abono.setMonto(monto);
        abono.setFecha(LocalDateTime.now());
        abono.setUsuario(usuario);
        abono.setNota(nota == null || nota.isBlank() ? null : nota.trim());
        Abono saved = abonoRepo.save(abono);
        clientes.recalcularSaldo(c.getId());
        audit.log(usuario, "ABONO " + c.getNombre() + " $" + String.format("%.2f", monto));
        return saved;
    }

    public void recalcular(String clienteId) {
        clientes.recalcularSaldo(clienteId);
    }

    public void liberar(Venta v) {
        if (!esCredito(v)) return;
        v.setSaldoPendiente(0d);
    }

    public Map<String, Object> resumen() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("cartera", repo.sumSaldo());
        r.put("clientesConSaldo", repo.countBySaldoGreaterThan(0));
        return r;
    }

    public Map<String, Object> estado(String clienteId) {
        Cliente c = clientes.get(clienteId);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("cliente", c);
        r.put("saldo", c.getSaldo());
        r.put("limite", c.getLimiteCredito());
        r.put("disponible", disponible(c));
        r.put("creditos", ventaRepo.findByClienteIdAndTipoPagoOrderByFechaDesc(clienteId, "CREDITO"));
        r.put("abiertas", ventaRepo.findByClienteIdAndCanceladaFalseAndEstadoOrderByFechaDesc(clienteId, "ABIERTA"));
        r.put("apartados", ventaRepo.findByClienteIdAndCanceladaFalseAndEstadoOrderByFechaDesc(clienteId, "APARTADO"));
        r.put("abonos", abonoRepo.findByClienteIdOrderByFechaDesc(clienteId));
        return r;
    }

    /** Ingreso de caja que no cambia el saldo: liquidación cobrada otro día. */
    public Abono registrarIngreso(String clienteId, String ventaId, double monto, String nota, String usuario) {
        Abono abono = new Abono();
        abono.setClienteId(clienteId);
        abono.setVentaId(ventaId);
        abono.setMonto(ClienteService.redondear(monto));
        abono.setFecha(LocalDateTime.now());
        abono.setUsuario(usuario);
        abono.setNota(nota);
        return abonoRepo.save(abono);
    }

    public Cliente cliente(String id) {
        return clientes.get(id);
    }

    public List<Cliente> cartera() {
        return repo.findBySaldoGreaterThanOrderBySaldoDesc(0);
    }

    public List<Venta> creditosDe(String clienteId) {
        return ventaRepo.findByClienteIdAndTipoPagoOrderByFechaDesc(clienteId, "CREDITO");
    }

    public List<Abono> abonosDe(String clienteId) {
        return abonoRepo.findByClienteIdOrderByFechaDesc(clienteId);
    }

    public List<Abono> abonosEntre(LocalDateTime inicio, LocalDateTime fin) {
        return abonoRepo.findByFechaBetweenOrderByFechaAsc(inicio, fin);
    }

    public List<Abono> abonosHoy() {
        LocalDate hoy = LocalDate.now();
        return abonosEntre(hoy.atStartOfDay(), hoy.atTime(23, 59, 59, 999_999_999));
    }

    public static Double disponible(Cliente c) {
        if (c.getLimiteCredito() <= 0) return null;
        return ClienteService.redondear(Math.max(0, c.getLimiteCredito() - c.getSaldo()));
    }
}
