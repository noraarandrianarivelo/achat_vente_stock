package com.itu.achat_vente_stock.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itu.achat_vente_stock.entities.PropositionAchat;

public interface PropositionAchatRepository extends JpaRepository<PropositionAchat, Integer> {

    // Propositions qui attendent la décision de la Direction.
    List<PropositionAchat> findByStatutAndValidateurDirectionIsNullOrderByDateCreationAscIdAsc(String statut);

    // Empêche deux décisions simultanées sur la même proposition.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PropositionAchat p where p.id = :id")
    Optional<PropositionAchat> findByIdForUpdate(@Param("id") Integer id);
}