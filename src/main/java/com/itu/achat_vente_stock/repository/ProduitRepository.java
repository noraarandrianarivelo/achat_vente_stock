package com.itu.achat_vente_stock.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itu.achat_vente_stock.entities.Produit;

public interface ProduitRepository extends JpaRepository<Produit, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Produit p where p.id = :id")
    Optional<Produit> findByIdForUpdate(@Param("id") Integer id);

    List<Produit> findByEstMatierePremiereFalse(Sort sort);
}
