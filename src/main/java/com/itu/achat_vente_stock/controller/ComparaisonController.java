package com.itu.achat_vente_stock.controller;

import java.math.BigDecimal;
import java.util.NoSuchElementException;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.SessionAttribute;
import com.itu.achat_vente_stock.service.PropositionService;

import com.itu.achat_vente_stock.service.AchatService;
import com.itu.achat_vente_stock.service.ComparaisonService;

@Controller
@RequestMapping("/achats/comparaison")
public class ComparaisonController {

    private final ComparaisonService comparaison;
    private final AchatService achats;
    private final PropositionService propositions;

    public ComparaisonController(ComparaisonService comparaison, AchatService achats,
                                 PropositionService propositions) {
        this.comparaison = comparaison;
        this.achats = achats;
        this.propositions = propositions;
    }

    @ModelAttribute
    void verifierAcces(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute("utilisateurId") instanceof Integer utilisateurId)) {
            throw new ConnexionRequise();
        }
        achats.verifierAcheteur(utilisateurId);
        if ("POST".equals(request.getMethod())) {
            var jeton = session.getAttribute("jetonAchat");
            if (jeton == null || !jeton.equals(request.getParameter("jeton"))) {
                throw new SecurityException("Formulaire expiré. Rechargez la page.");
            }
        }
    }

        // ===== Simulation de comparaison (étape 7) =====

    @GetMapping
    public String comparer(@RequestParam(required = false) Integer produitId,
                           @RequestParam(defaultValue = "") String quantite, Model model) {
        model.addAttribute("produits", comparaison.produitsActifs());
        model.addAttribute("produitId", produitId);
        model.addAttribute("quantite", quantite);
        if (produitId != null) {
            try {
                var q = new BigDecimal(quantite.strip());
                model.addAttribute("resultat", comparaison.comparer(produitId, q));
            } catch (NumberFormatException exception) {
                model.addAttribute("erreur", "La quantité doit être un nombre.");
            } catch (IllegalArgumentException exception) {
                model.addAttribute("erreur", exception.getMessage());
            }
        }
        return "comparaison";
    }

        // ===== Comparaison pour un besoin et choix du fournisseur (étape 8) =====

    @GetMapping("/besoins/{id}")
    public String comparerBesoin(@PathVariable int id, Model model, RedirectAttributes redirect) {
        var situation = propositions.situation(id);
        try {
            model.addAttribute("resultat", propositions.comparerPourBesoin(situation));
        } catch (IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
            return "redirect:/achats/besoins";
        }
        model.addAttribute("besoin", situation);
        return "comparaison-besoin";
    }

    @PostMapping("/besoins/{id}/choisir")
    public String choisir(@PathVariable int id, @RequestParam int offreId,
                          @SessionAttribute("utilisateurId") int utilisateurId, RedirectAttributes redirect) {
        try {
            var p = propositions.choisir(id, offreId, utilisateurId);
            redirect.addFlashAttribute("message", "Proposition d'achat créée : "
                    + p.getOffre().getFournisseur().getNom() + ", coût total "
                    + p.getMontantTotal().toPlainString() + " Ar. Elle attend la validation de la Direction.");
        } catch (IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
        }
        return "redirect:/achats/besoins";
    }



    // ===== Paramètres de comparaison (étape 6) =====

    @GetMapping("/parametres")
    public String parametres(Model model) {
        var p = comparaison.parametres();
        renseignerParametres(model, p.getSeuilEcartPrixPct().toPlainString(),
                String.valueOf(p.getSeuilEcartLivraisonJours()),
                String.valueOf(p.getSeuilEcartPaiementJours()),
                String.valueOf(p.getNbMinFournisseurs()));
        return "comparaison-parametres";
    }

    @PostMapping("/parametres")
    public String modifierParametres(@RequestParam(defaultValue = "") String seuilPrix,
                                     @RequestParam(defaultValue = "") String seuilLivraison,
                                     @RequestParam(defaultValue = "") String seuilPaiement,
                                     @RequestParam(defaultValue = "") String nbMin,
                                     Model model, RedirectAttributes redirect) {
        try {
            comparaison.modifierParametres(seuilPrix, seuilLivraison, seuilPaiement, nbMin);
        } catch (IllegalArgumentException exception) {
            model.addAttribute("erreur", exception.getMessage());
            renseignerParametres(model, seuilPrix, seuilLivraison, seuilPaiement, nbMin);
            return "comparaison-parametres";
        }
        redirect.addFlashAttribute("message", "Paramètres enregistrés.");
        return "redirect:/achats/comparaison/parametres";
    }

    private void renseignerParametres(Model model, String seuilPrix, String seuilLivraison,
                                      String seuilPaiement, String nbMin) {
        model.addAttribute("seuilPrix", seuilPrix);
        model.addAttribute("seuilLivraison", seuilLivraison);
        model.addAttribute("seuilPaiement", seuilPaiement);
        model.addAttribute("nbMin", nbMin);
        model.addAttribute("minFournisseurs", ComparaisonService.MIN_FOURNISSEURS);
    }

    @ExceptionHandler(ConnexionRequise.class)
    String connexionRequise() {
        return "redirect:/login";
    }

    @ExceptionHandler(SecurityException.class)
    ResponseEntity<String> accesInterdit(SecurityException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(exception.getMessage());
    }

    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<String> introuvable(NoSuchElementException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(exception.getMessage());
    }

    private static class ConnexionRequise extends RuntimeException {
    }
}