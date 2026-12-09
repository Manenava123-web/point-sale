package mx.com.sale.repository;

import mx.com.sale.model.Cliente;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ClienteRepository extends JpaRepository<Cliente, String> {

    @Query("""
            SELECT c FROM Cliente c
            WHERE (:q = '' OR LOWER(c.nombre) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(c.telefono, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(c.rfc, '')) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:activos = false OR c.activo = true)
              AND (:conSaldo = false OR c.saldo > 0)
            """)
    Page<Cliente> filtrar(@Param("q") String q,
                          @Param("activos") boolean activos,
                          @Param("conSaldo") boolean conSaldo,
                          Pageable pageable);

    List<Cliente> findBySaldoGreaterThanOrderBySaldoDesc(double saldo);

    @Query("SELECT COALESCE(SUM(c.saldo), 0) FROM Cliente c")
    double sumSaldo();

    long countBySaldoGreaterThan(double saldo);
}
