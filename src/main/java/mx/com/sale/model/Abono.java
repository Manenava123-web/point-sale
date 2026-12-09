package mx.com.sale.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "abonos")
public class Abono {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(nullable = false)
    String clienteId;

    /** Vacío cuando el abono se reparte entre varias ventas a crédito. */
    String ventaId;

    double monto;

    LocalDateTime fecha;

    String usuario;

    @Column(length = 300)
    String nota;
}
