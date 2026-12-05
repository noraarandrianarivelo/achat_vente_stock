package com.itu.achat_vente_stock.repository;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import com.itu.achat_vente_stock.entities.Besoin;

public interface BesoinRepository extends JpaRepository<Besoin, Integer> {

    List<Besoin> findByDepartementIdAndStatut(Integer departementId, String statut, Sort sort);
}
