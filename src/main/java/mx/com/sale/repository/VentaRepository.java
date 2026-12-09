package mx.com.sale.repository;

import mx.com.sale.model.Venta;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface VentaRepository extends JpaRepository<Venta, String> {

    List<Venta> findByCanceladaFalseAndFechaBetween(LocalDateTime inicio, LocalDateTime fin);
    List<Venta> findByCanceladaFalseAndUsuarioInAndFechaBetween(
            java.util.Collection<String> usuarios, LocalDateTime inicio, LocalDateTime fin);

    Page<Venta> findAllByOrderByFechaDesc(Pageable pageable);

    Page<Venta> findAllByFechaBetweenOrderByFechaDesc(LocalDateTime inicio, LocalDateTime fin, Pageable pageable);

    @Query("SELECT v FROM Venta v WHERE LOWER(v.id) LIKE LOWER(CONCAT(:prefix, '%')) ORDER BY v.fecha DESC")
    List<Venta> findByIdPrefix(@Param("prefix") String prefix);

    @Query("""
            SELECT COALESCE(SUM(v.saldoPendiente), 0) FROM Venta v
            WHERE v.clienteId = :clienteId AND v.cancelada = false AND v.tipoPago = 'CREDITO'
            """)
    double saldoDeCliente(@Param("clienteId") String clienteId);

    List<Venta> findByClienteIdAndTipoPagoOrderByFechaDesc(String clienteId, String tipoPago);

    List<Venta> findByClienteIdAndCanceladaFalseAndTipoPagoAndSaldoPendienteGreaterThanOrderByFechaAsc(
            String clienteId, String tipoPago, double saldo);

    List<Venta> findByCanceladaFalseAndEstadoInOrderByFechaDesc(Collection<String> estados);

    List<Venta> findByClienteIdAndCanceladaFalseAndEstadoOrderByFechaDesc(String clienteId, String estado);
}
