package mx.com.sale.repository;

import mx.com.sale.model.Abono;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface AbonoRepository extends JpaRepository<Abono, String> {

    List<Abono> findByClienteIdOrderByFechaDesc(String clienteId);

    List<Abono> findByFechaBetweenOrderByFechaAsc(LocalDateTime inicio, LocalDateTime fin);
}
