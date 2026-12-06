package com.itu.achat_vente_stock.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.itu.achat_vente_stock.entities.Fournisseur;

public interface FournisseurRepository extends JpaRepository<Fournisseur, Integer> {
}