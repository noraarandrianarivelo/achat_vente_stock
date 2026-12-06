package com.itu.achat_vente_stock.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.itu.achat_vente_stock.entities.OffreFournisseur;

public interface OffreFournisseurRepository extends JpaRepository<OffreFournisseur, Integer> {

    // Les offres d'un fournisseur, triées par nom de produit (page "offres").
    List<OffreFournisseur> findByFournisseurIdOrderByProduitNom(Integer fournisseurId);

    // Respecte le UNIQUE (fournisseur_id, produit_id) avant d'insérer.
    boolean existsByFournisseurIdAndProduitId(Integer fournisseurId, Integer produitId);

    // Les offres d'un produit chez les fournisseurs actifs (comparaison).
    List<OffreFournisseur> findByProduitIdAndFournisseurActifTrue(Integer produitId);
}