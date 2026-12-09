package mx.com.sale.service;

import lombok.RequiredArgsConstructor;
import mx.com.sale.model.Venta;
import mx.com.sale.repository.VentaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VentaService {

    final VentaRepository repo;
    final ProductoService  ps;
    final AuditService     audit;
    final CreditoService   credito;

    @Transactional
    public Venta crear(Venta v) {
        v.setFecha(LocalDateTime.now());

        double total = 0;
        Map<String, Integer> cantidades = new LinkedHashMap<>();
        for (var item : v.getItems()) {
            cantidades.merge(item.getId(), 1, Integer::sum);
            total += item.getPrice();
        }
        cantidades.forEach(ps::descontar);

        v.setTotal(total);
        String tipo = v.getTipoPago() == null ? "EFECTIVO" : v.getTipoPago().trim().toUpperCase();
        boolean aCredito = false;
        switch (tipo) {
            case "CREDITO" -> {
                credito.preparar(v);
                v.setEstado("CERRADA");
                aCredito = true;
            }
            case "ABIERTA" -> prepararCuenta(v, false);
            case "APARTADO" -> prepararCuenta(v, true);
            default -> {
                if (v.getClienteId() == null || v.getClienteId().isBlank()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona un cliente");
                }
                var cliente = credito.cliente(v.getClienteId());
                if (!cliente.isActivo()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El cliente está inactivo");
                }
                v.setTipoPago("EFECTIVO");
                v.setEstado("CERRADA");
                v.setClienteNombre(cliente.getNombre());
                v.setSaldoPendiente(0d);
                if (v.getMontoPagado() != null) {
                    v.setCambio(Math.max(0, v.getMontoPagado() - total));
                }
            }
        }

        Venta saved = repo.save(v);
        if (aCredito) {
            credito.recalcular(saved.getClienteId());
        }
        audit.log(v.getUsuario(), "VENTA " + saved.getId());
        return saved;
    }

    @Transactional
    public Venta agregarItems(String id, List<mx.com.sale.model.Producto> items) {
        Venta v = buscar(id);
        if (v.isCancelada() || !"ABIERTA".equals(v.getEstado())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Solo se agregan productos a una venta abierta");
        }
        if (items == null || items.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No hay productos para agregar");
        }

        Map<String, Integer> cantidades = new LinkedHashMap<>();
        for (var item : items) {
            cantidades.merge(item.getId(), 1, Integer::sum);
        }
        cantidades.forEach(ps::descontar);

        List<mx.com.sale.model.Producto> todos = new ArrayList<>();
        if (v.getItems() != null) todos.addAll(v.getItems());
        todos.addAll(items);
        v.setItems(todos);
        double total = todos.stream().mapToDouble(mx.com.sale.model.Producto::getPrice).sum();
        v.setTotal(ClienteService.redondear(total));
        double pagado = v.getMontoPagado() == null ? 0 : v.getMontoPagado();
        v.setSaldoPendiente(ClienteService.redondear(Math.max(0, total - pagado)));

        Venta saved = repo.save(v);
        audit.log(v.getUsuario(), "VENTA ABIERTA +" + items.size() + " " + saved.getId());
        return saved;
    }

    @Transactional
    public Venta liquidar(String id, String tipoPago, Double montoPagado, String usuario) {
        Venta v = buscar(id);
        if (v.isCancelada() || !"ABIERTA".equals(v.getEstado())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Esta venta no está abierta");
        }
        String tipo = tipoPago == null ? "EFECTIVO" : tipoPago.trim().toUpperCase();
        double recibido = montoPagado == null ? 0 : montoPagado;
        v.setMontoPagado(recibido);
        v.setFechaLiquidacion(LocalDateTime.now());

        if ("CREDITO".equals(tipo)) {
            credito.preparar(v);
            v.setEstado("CERRADA");
            if (recibido > 0.009 && v.getFecha().toLocalDate().isBefore(LocalDate.now())) {
                credito.registrarIngreso(v.getClienteId(), v.getId(), recibido, "Anticipo al liquidar", usuario);
            }
            Venta saved = repo.save(v);
            credito.recalcular(saved.getClienteId());
            audit.log(usuario, "LIQUIDAR CREDITO " + saved.getId());
            return saved;
        }
        if (!"EFECTIVO".equals(tipo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Liquida en efectivo o a crédito");
        }
        if (recibido + 0.009 < v.getTotal()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El monto no cubre el total de la venta abierta");
        }
        v.setTipoPago("EFECTIVO");
        v.setEstado("CERRADA");
        v.setCambio(ClienteService.redondear(Math.max(0, recibido - v.getTotal())));
        v.setSaldoPendiente(0d);
        if (v.getFecha().toLocalDate().isBefore(LocalDate.now())) {
            credito.registrarIngreso(v.getClienteId(), v.getId(), v.getTotal(), "Liquidación de venta abierta", usuario);
        }
        Venta saved = repo.save(v);
        audit.log(usuario, "LIQUIDAR EFECTIVO " + saved.getId());
        return saved;
    }

    public List<Venta> pendientes() {
        return repo.findByCanceladaFalseAndEstadoInOrderByFechaDesc(List.of("ABIERTA", "APARTADO"));
    }

    private void prepararCuenta(Venta v, boolean apartado) {
        if (v.getClienteId() == null || v.getClienteId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona un cliente");
        }
        var cliente = credito.cliente(v.getClienteId());
        if (!cliente.isActivo()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El cliente está inactivo");
        }
        double anticipo = v.getMontoPagado() == null ? 0 : v.getMontoPagado();
        if (anticipo < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El anticipo no puede ser negativo");
        }
        if (apartado) {
            if (anticipo <= 0.009) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El apartado requiere un anticipo");
            }
            if (anticipo + 0.009 >= v.getTotal()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El anticipo cubre el total. Cóbrala en efectivo");
            }
            v.setTipoPago("APARTADO");
            v.setEstado("APARTADO");
            v.setSaldoPendiente(ClienteService.redondear(v.getTotal() - anticipo));
        } else {
            anticipo = 0;
            v.setTipoPago("ABIERTA");
            v.setEstado("ABIERTA");
            v.setSaldoPendiente(ClienteService.redondear(v.getTotal()));
        }
        v.setClienteNombre(cliente.getNombre());
        v.setMontoPagado(ClienteService.redondear(anticipo));
        v.setCambio(0d);
    }

    private Venta buscar(String id) {
        return repo.findById(id)
                .or(() -> repo.findByIdPrefix(id.toLowerCase()).stream().findFirst())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venta no encontrada"));
    }

    @Transactional
    public Venta cancelar(String id, String usuario) {
        Venta v = repo.findById(id)
                .or(() -> repo.findByIdPrefix(id.toLowerCase()).stream().findFirst())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venta no encontrada"));

        if (v.isCancelada())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La venta ya está cancelada");

        if (v.getItems() != null) {
            Map<String, Integer> cantidades = new LinkedHashMap<>();
            for (var item : v.getItems()) {
                cantidades.merge(item.getId(), 1, Integer::sum);
            }
            cantidades.forEach(ps::restaurar);
        }

        v.setCancelada(true);
        v.setFechaCancelacion(LocalDateTime.now());
        v.setCanceladaPor(usuario);
        credito.liberar(v);

        Venta saved = repo.save(v);
        if (saved.getClienteId() != null) {
            credito.recalcular(saved.getClienteId());
        }
        audit.log(usuario, "CANCELACION " + saved.getId());
        return saved;
    }

    public Page<Venta> listar(int page, int size, LocalDate desde, LocalDate hasta) {
        PageRequest pr = PageRequest.of(page, size);
        if (desde != null && hasta != null)
            return repo.findAllByFechaBetweenOrderByFechaDesc(
                    desde.atStartOfDay(), hasta.atTime(23, 59, 59, 999_999_999), pr);
        return repo.findAllByOrderByFechaDesc(pr);
    }

    public Venta get(String id) {
        return repo.findById(id)
                .or(() -> repo.findByIdPrefix(id.toLowerCase()).stream().findFirst())
                .orElse(null);
    }

    public List<Venta> all() {
        return repo.findAll();
    }
}
