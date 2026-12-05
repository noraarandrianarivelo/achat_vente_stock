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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.itu.achat_vente_stock.service.AchatService;

@Controller
@RequestMapping("/achats")
public class AchatController {

    private final AchatService achats;

    public AchatController(AchatService achats) {
        this.achats = achats;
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

    @GetMapping("/produits")
    public String produits(Model model) {
        model.addAttribute("produits", achats.listerProduits());
        return "achat-produits";
    }

    @GetMapping({"/produits/nouveau", "/produits/{id}/modifier"})
    public String formulaire(@PathVariable(required = false) Integer id, Model model) {
        if (id == null) {
            renseignerFormulaire(model, null, "", "piece", false);
        } else {
            var produit = achats.produit(id);
            renseignerFormulaire(model, id, produit.getNom(), produit.getUnite(), produit.isMatierePremiere());
        }
        return "achat-produit-form";
    }

    @PostMapping({"/produits", "/produits/{id}"})
    public String enregistrer(@PathVariable(required = false) Integer id,
                              @RequestParam(defaultValue = "") String nom,
                              @RequestParam(defaultValue = "") String unite,
                              @RequestParam(defaultValue = "false") boolean matierePremiere,
                              Model model, RedirectAttributes redirect) {
        try {
            achats.enregistrerProduit(id, nom, unite, matierePremiere);
        } catch (IllegalArgumentException exception) {
            model.addAttribute("erreur", exception.getMessage());
            renseignerFormulaire(model, id, nom, unite, matierePremiere);
            return "achat-produit-form";
        }
        redirect.addFlashAttribute("message", id == null ? "Produit créé." : "Produit modifié.");
        return "redirect:/achats/produits";
    }

    private void renseignerFormulaire(Model model, Integer id, String nom, String unite, boolean matierePremiere) {
        model.addAttribute("idProduit", id);
        model.addAttribute("nom", nom);
        model.addAttribute("unite", unite);
        model.addAttribute("matierePremiere", matierePremiere);
    }

    @PostMapping("/produits/{id}/archiver")
    public String archiver(@PathVariable int id, RedirectAttributes redirect) {
        achats.archiverProduit(id);
        redirect.addFlashAttribute("message", "Produit archivé.");
        return "redirect:/achats/produits";
    }

    @GetMapping("/besoins")
    public String besoins(Model model) {
        model.addAttribute("besoins", achats.besoinsApprouves());
        return "achat-besoins";
    }

    @PostMapping("/besoins/{id}/distribuer")
    public String distribuer(@PathVariable int id, @SessionAttribute("utilisateurId") int utilisateurId,
                             @RequestParam BigDecimal quantite, @RequestParam BigDecimal dejaDistribuee,
                             RedirectAttributes redirect) {
        try {
            boolean satisfait = achats.distribuer(id, utilisateurId, quantite, dejaDistribuee);
            redirect.addFlashAttribute("message", satisfait
                    ? "Distribution enregistrée. Le besoin est satisfait."
                    : "Distribution partielle enregistrée.");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
        }
        return "redirect:/achats/besoins";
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
