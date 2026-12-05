package com.itu.achat_vente_stock.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itu.achat_vente_stock.entities.Besoin;

public interface BesoinRepository extends JpaRepository<Besoin, Integer> {

    List<Besoin> findByDepartementIdAndStatut(Integer departementId, String statut, Sort sort);

    // Empêche deux décisions simultanées sur le même besoin.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Besoin b where b.id = :id")
    Optional<Besoin> findByIdForUpdate(@Param("id") Integer id);
}
