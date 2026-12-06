package com.itu.achat_vente_stock.service;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.regex.Pattern;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itu.achat_vente_stock.entities.Fournisseur;
import com.itu.achat_vente_stock.repository.FournisseurRepository;

@Service
public class FournisseurService {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final FournisseurRepository fournisseurs;

    public FournisseurService(FournisseurRepository fournisseurs) {
        this.fournisseurs = fournisseurs;
    }

    public List<Fournisseur> lister() {
        return fournisseurs.findAll(Sort.by("nom", "id"));
    }

    public Fournisseur fournisseur(int id) {
        return fournisseurs.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Fournisseur introuvable."));
    }

    @Transactional
    public void enregistrer(Integer id, String nom, String telephone, String email, String adresse) {
        nom = nom.strip();
        telephone = optionnel(telephone);
        email = optionnel(email);
        adresse = optionnel(adresse);

        if (nom.isEmpty() || nom.length() > 150) {
            throw new IllegalArgumentException("Indiquez un nom de 1 à 150 caractères.");
        }
        if (telephone != null && telephone.length() > 30) {
            throw new IllegalArgumentException("Le téléphone ne doit pas dépasser 30 caractères.");
        }
        if (email != null && (email.length() > 150 || !EMAIL.matcher(email).matches())) {
            throw new IllegalArgumentException("Adresse email invalide.");
        }

        if (id == null) {
            fournisseurs.save(new Fournisseur(nom, telephone, email, adresse));
        } else {
            fournisseur(id).modifier(nom, telephone, email, adresse);
        }
    }

    @Transactional
    public void changerEtat(int id, boolean actif) {
        var fournisseur = fournisseur(id);
        if (actif) {
            fournisseur.activer();
        } else {
            fournisseur.desactiver();
        }
    }

    // Un champ facultatif vide est enregistré NULL, pas "".
    private static String optionnel(String valeur) {
        valeur = valeur.strip();
        return valeur.isEmpty() ? null : valeur;
    }
}