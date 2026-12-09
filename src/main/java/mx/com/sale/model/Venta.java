package mx.com.sale.model;

import jakarta.persistence.*;
import lombok.*;
import mx.com.sale.config.ProductosConverter;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "ventas")
public class Venta {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    /* Guardamos los items como JSON para preservar precio histórico */
    @Column(columnDefinition = "TEXT")
    @Convert(converter = ProductosConverter.class)
    List<Producto> items;

    double total;

    LocalDateTime fecha;

    String usuario;

    @Column(columnDefinition = "TINYINT(1) DEFAULT 0", nullable = false)
    boolean cancelada;

    Double montoPagado;
    Double cambio;
    LocalDateTime fechaCancelacion;
    String canceladaPor;

    /** EFECTIVO, CREDITO, ABIERTA o APARTADO. Las ventas anteriores quedan en efectivo. */
    String tipoPago;

    /**
     * CERRADA cuando ya se cobró o se pasó a crédito.
     * ABIERTA: se le pueden seguir agregando productos.
     * APARTADO: la mercancía está reservada hasta liquidar el saldo.
     * Nulo equivale a cerrada (ventas anteriores).
     */
    String estado;

    String clienteId;
    String clienteNombre;

    /** Saldo que el cliente aún debe de esta venta. En efectivo es 0. */
    Double saldoPendiente;

    LocalDateTime fechaLiquidacion;
}
