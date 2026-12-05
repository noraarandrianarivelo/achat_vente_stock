package com.itu.achat_vente_stock.repository;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import com.itu.achat_vente_stock.entities.Produit;

public interface ProduitRepository extends JpaRepository<Produit, Integer> {

    List<Produit> findByEstMatierePremiereFalse(Sort sort);
}
