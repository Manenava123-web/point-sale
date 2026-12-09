package mx.com.sale.service;

import lombok.RequiredArgsConstructor;
import mx.com.sale.model.Cliente;
import mx.com.sale.repository.ClienteRepository;
import mx.com.sale.repository.VentaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class ClienteService {

    final ClienteRepository repo;
    final VentaRepository   ventaRepo;

    public Page<Cliente> listar(String q, boolean soloActivos, boolean conSaldo, int page, int size) {
        String texto = q == null ? "" : q.trim();
        return repo.filtrar(texto, soloActivos, conSaldo,
                PageRequest.of(page, size, Sort.by("nombre")));
    }

    public Cliente get(String id) {
        return repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente no encontrado"));
    }

    @Transactional
    public Cliente crear(Cliente c) {
        c.setId(null);
        c.setNombre(requerido(c.getNombre()));
        c.setTelefono(limpio(c.getTelefono()));
        c.setDireccion(limpio(c.getDireccion()));
        c.setRfc(rfc(c.getRfc()));
        c.setNotas(limpio(c.getNotas()));
        c.setLimiteCredito(limite(c.getLimiteCredito()));
        c.setSaldo(0);
        c.setActivo(true);
        c.setFechaAlta(LocalDateTime.now());
        return repo.save(c);
    }

    @Transactional
    public Cliente actualizar(String id, Cliente datos) {
        Cliente c = get(id);
        c.setNombre(requerido(datos.getNombre()));
        c.setTelefono(limpio(datos.getTelefono()));
        c.setDireccion(limpio(datos.getDireccion()));
        c.setRfc(rfc(datos.getRfc()));
        c.setNotas(limpio(datos.getNotas()));
        double nuevoLimite = limite(datos.getLimiteCredito());
        if (nuevoLimite > 0 && c.getSaldo() - nuevoLimite > 0.009) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El límite no puede ser menor al saldo actual");
        }
        c.setLimiteCredito(nuevoLimite);
        return repo.save(c);
    }

    @Transactional
    public Cliente toggleActivo(String id) {
        Cliente c = get(id);
        c.setActivo(!c.isActivo());
        return repo.save(c);
    }

    @Transactional
    public void recalcularSaldo(String clienteId) {
        if (clienteId == null || clienteId.isBlank()) return;
        repo.findById(clienteId).ifPresent(c -> {
            c.setSaldo(redondear(ventaRepo.saldoDeCliente(clienteId)));
            repo.save(c);
        });
    }

    private static String requerido(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre del cliente es obligatorio");
        }
        return nombre.trim();
    }

    private static double limite(double valor) {
        if (valor < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El límite de crédito no puede ser negativo");
        }
        return redondear(valor);
    }

    private static String rfc(String valor) {
        String limpio = limpio(valor);
        if (limpio == null) return null;
        return limpio.toUpperCase();
    }

    private static String limpio(String valor) {
        if (valor == null) return null;
        String t = valor.trim();
        return t.isEmpty() ? null : t;
    }

    static double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }
}
