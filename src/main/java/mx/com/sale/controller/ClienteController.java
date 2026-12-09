package mx.com.sale.controller;

import jakarta.annotation.security.RolesAllowed;
import lombok.RequiredArgsConstructor;
import mx.com.sale.model.Abono;
import mx.com.sale.model.Cliente;
import mx.com.sale.service.ClienteService;
import mx.com.sale.service.CreditoService;
import mx.com.sale.service.UsuarioService;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/clients")
@RequiredArgsConstructor
public class ClienteController {

    final ClienteService clientes;
    final CreditoService credito;
    final UsuarioService usuarios;

    @GetMapping("/resumen")
    public Map<String, Object> resumen() {
        return credito.resumen();
    }

    @GetMapping
    public Page<Cliente> listar(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean activos,
            @RequestParam(defaultValue = "false") boolean conSaldo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return clientes.listar(search, activos, conSaldo, page, size);
    }

    @GetMapping("/{id}")
    public Cliente get(@PathVariable String id) {
        return clientes.get(id);
    }

    @GetMapping("/{id}/estado")
    public Map<String, Object> estado(@PathVariable String id) {
        return credito.estado(id);
    }

    @RolesAllowed("ADMIN")
    @PostMapping
    public Cliente crear(@RequestBody Cliente cliente) {
        return clientes.crear(cliente);
    }

    @RolesAllowed("ADMIN")
    @PutMapping("/{id}")
    public Cliente actualizar(@PathVariable String id, @RequestBody Cliente cliente) {
        return clientes.actualizar(id, cliente);
    }

    @RolesAllowed("ADMIN")
    @PatchMapping("/{id}/activo")
    public Cliente toggleActivo(@PathVariable String id) {
        return clientes.toggleActivo(id);
    }

    @PostMapping("/{id}/abonos")
    public Abono abonar(@PathVariable String id,
                        @RequestBody Map<String, Object> body,
                        Authentication auth) {
        double monto = numero(body.get("monto"));
        String ventaId = body.get("ventaId") == null ? null : body.get("ventaId").toString();
        String nota = body.get("nota") == null ? null : body.get("nota").toString();
        String usuario = auth == null ? "sistema" : usuarios.resolveNombre(auth.getName());
        return credito.abonar(id, monto, ventaId, nota, usuario);
    }

    private static double numero(Object valor) {
        if (valor instanceof Number n) return n.doubleValue();
        if (valor == null) return 0;
        try {
            return Double.parseDouble(valor.toString());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
