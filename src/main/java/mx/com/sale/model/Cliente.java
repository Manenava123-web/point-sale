package mx.com.sale.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "clientes")
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(nullable = false)
    String nombre;

    String telefono;
    String direccion;

    @Column(length = 20)
    String rfc;

    /** 0 = sin límite de crédito. */
    double limiteCredito;

    double saldo;

    @Column(length = 500)
    String notas;

    boolean activo;

    LocalDateTime fechaAlta;
}
