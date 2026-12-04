package com.recetaya.inv.repository;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.recetaya.inv.model.Sucursal;

@Repository
public interface SucursalRepository
        extends JpaRepository<Sucursal, Long> {

    Optional<Sucursal> findByNombreSucursal(
            String nombreSucursal
    );

    boolean existsByNombreSucursal(
            String nombreSucursal
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Sucursal s WHERE s.idSucursal = :id")
    Optional<Sucursal> buscarParaReserva(
            @Param("id") Long id
    );
}
