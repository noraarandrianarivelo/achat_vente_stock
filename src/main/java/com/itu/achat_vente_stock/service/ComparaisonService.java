package com.itu.achat_vente_stock.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itu.achat_vente_stock.entities.OffreFournisseur;
import com.itu.achat_vente_stock.entities.ParametreComparaison;
import com.itu.achat_vente_stock.entities.Produit;
import com.itu.achat_vente_stock.repository.OffreFournisseurRepository;
import com.itu.achat_vente_stock.repository.ParametreComparaisonRepository;
import com.itu.achat_vente_stock.repository.ProduitRepository;

@Service
public class ComparaisonService {

    // Règle du Todo : au moins 3 fournisseurs consultés.
    public static final int MIN_FOURNISSEURS = 3;

    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    private final ParametreComparaisonRepository parametres;
    private final OffreFournisseurRepository offres;
    private final ProduitRepository produits;

    public ComparaisonService(ParametreComparaisonRepository parametres, OffreFournisseurRepository offres,
                              ProduitRepository produits) {
        this.parametres = parametres;
        this.offres = offres;
        this.produits = produits;
    }

    // ===== Résultat de la comparaison =====

    // Une ligne du classement. Les écarts sont calculés par rapport à l'offre classée 1re.
    public record OffreComparee(int rang, OffreFournisseur offre, BigDecimal montantTotal,
                                BigDecimal ecartMontant, BigDecimal ecartMontantPct,
                                int ecartLivraisonJours, int ecartPaiementJours) {
    }

    public record ResultatComparaison(Produit produit, BigDecimal quantite, ParametreComparaison parametres,
                                      List<OffreComparee> classement) {

        public boolean suffisant() {
            return classement.size() >= parametres.getNbMinFournisseurs();
        }

        public OffreComparee meilleure() {
            return classement.isEmpty() ? null : classement.get(0);
        }
    }

    // ===== Comparaison et classement (étape 7) =====

    public List<Produit> produitsActifs() {
        return produits.findAll(Sort.by("nom", "id")).stream().filter(Produit::isActif).toList();
    }

    public ResultatComparaison comparer(int produitId, BigDecimal quantite) {
        if (quantite == null || quantite.signum() <= 0) {
            throw new IllegalArgumentException("La quantité doit être strictement positive.");
        }
        var produit = produits.findById(produitId)
                .orElseThrow(() -> new NoSuchElementException("Produit introuvable."));
        var p = parametres();
        var candidates = offres.findByProduitIdAndFournisseurActifTrue(produitId);
        if (candidates.isEmpty()) {
            return new ResultatComparaison(produit, quantite, p, List.of());
        }

        // 1) Les références : meilleur montant, livraison la plus rapide, paiement le plus long.
        var montantMin = candidates.stream().map(o -> o.montantTotal(quantite))
                .min(Comparator.naturalOrder()).orElseThrow();
        int livraisonMin = candidates.stream().mapToInt(OffreFournisseur::getDelaiLivraisonJours).min().orElseThrow();
        int paiementMax = candidates.stream().mapToInt(OffreFournisseur::getDelaiPaiementJours).max().orElseThrow();

        // 2) Le tri : tranche de prix, puis tranche de livraison, puis tranche de paiement.
        Comparator<OffreFournisseur> ordre = Comparator
                .comparing((OffreFournisseur o) -> tranchePrix(o.montantTotal(quantite), montantMin, p.getSeuilEcartPrixPct()))
                .thenComparingLong(o -> tranche(o.getDelaiLivraisonJours() - livraisonMin, p.getSeuilEcartLivraisonJours()))
                .thenComparingLong(o -> tranche(paiementMax - o.getDelaiPaiementJours(), p.getSeuilEcartPaiementJours()))
                // Départage final, pour un ordre toujours identique.
                .thenComparing(o -> o.montantTotal(quantite))
                .thenComparingInt(OffreFournisseur::getDelaiLivraisonJours)
                .thenComparing(OffreFournisseur::getDelaiPaiementJours, Comparator.reverseOrder())
                .thenComparing(o -> o.getFournisseur().getNom());
        var triees = candidates.stream().sorted(ordre).toList();

        // 3) Les KPI : écarts de chaque offre par rapport à la 1re.
        var premiere = triees.get(0);
        var montantPremiere = premiere.montantTotal(quantite);
        var classement = new ArrayList<OffreComparee>();
        for (int i = 0; i < triees.size(); i++) {
            var o = triees.get(i);
            var montant = o.montantTotal(quantite);
            var ecart = montant.subtract(montantPremiere);
            classement.add(new OffreComparee(i + 1, o, montant, ecart,
                    ecart.multiply(CENT).divide(montantPremiere, 2, RoundingMode.HALF_UP),
                    o.getDelaiLivraisonJours() - premiere.getDelaiLivraisonJours(),
                    o.getDelaiPaiementJours() - premiere.getDelaiPaiementJours()));
        }
        return new ResultatComparaison(produit, quantite, p, classement);
    }

    // Tranche de prix : écart en % par rapport au moins cher, divisé par le seuil, arrondi vers le bas.
    // Seuil 5 % : 0 à 4,99 % -> tranche 0 ; 5 à 9,99 % -> tranche 1 ; etc.
    private static BigDecimal tranchePrix(BigDecimal montant, BigDecimal montantMin, BigDecimal seuilPct) {
        var ecartPct = montant.subtract(montantMin).multiply(CENT).divide(montantMin, 6, RoundingMode.HALF_UP);
        if (seuilPct.signum() == 0) {
            return ecartPct;
        }
        return ecartPct.divide(seuilPct, 0, RoundingMode.FLOOR);
    }

    // Même principe pour les délais (en jours). Seuil 0 : chaque jour compte.
    private static long tranche(int ecartJours, int seuilJours) {
        return seuilJours == 0 ? ecartJours : ecartJours / seuilJours;
    }

    // ===== Paramètres (étape 6) =====

    public ParametreComparaison parametres() {
        return parametres.findById(ParametreComparaison.ID_UNIQUE)
                .orElseThrow(() -> new NoSuchElementException(
                        "Paramètres de comparaison absents : exécutez sql/init-fournisseurs.sql."));
    }

    @Transactional
    public void modifierParametres(String seuilPrix, String seuilLivraison,
                                   String seuilPaiement, String nbMin) {
        BigDecimal prix;
        try {
            prix = new BigDecimal(seuilPrix.strip());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Le seuil de prix doit être un nombre.");
        }
        if (prix.signum() < 0 || prix.compareTo(BigDecimal.valueOf(100)) > 0
                || prix.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Le seuil de prix doit être entre 0 et 100 %, avec 2 décimales au plus.");
        }
        int livraison = lireEntier(seuilLivraison, 0, 3650, "Le seuil de livraison");
        int paiement = lireEntier(seuilPaiement, 0, 3650, "Le seuil de paiement");
        int minimum = lireEntier(nbMin, MIN_FOURNISSEURS, 50, "Le nombre minimal de fournisseurs");
        parametres().modifier(prix, livraison, paiement, minimum);
    }

    private static int lireEntier(String valeur, int min, int max, String libelle) {
        try {
            int n = Integer.parseInt(valeur.strip());
            if (n < min || n > max) {
                throw new NumberFormatException();
            }
            return n;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(libelle + " doit être un entier entre " + min + " et " + max + ".");
        }
    }
}