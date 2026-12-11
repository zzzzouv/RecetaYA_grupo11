package com.recetaya.inv.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.recetaya.inv.model.StockSucursal;

@Repository
public interface StockSucursalRepository
        extends JpaRepository<StockSucursal, Long> {

    Optional<StockSucursal>
        findByMedicamentoIdMedicamentoAndSucursalIdSucursal(
            Long idMedicamento,
            Long idSucursal
        );

    List<StockSucursal> findBySucursalIdSucursal(
            Long idSucursal
    );

    boolean existsByMedicamento_IdMedicamento(Long idMedicamento);

    boolean existsBySucursal_IdSucursal(Long idSucursal);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT s FROM StockSucursal s
        WHERE s.medicamento.idMedicamento = :idMedicamento
        AND s.sucursal.idSucursal = :idSucursal
        """)
    Optional<StockSucursal> buscarParaReserva(
            @Param("idMedicamento") Long idMedicamento,
            @Param("idSucursal") Long idSucursal
    );
}
