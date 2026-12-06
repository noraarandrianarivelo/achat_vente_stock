package com.itu.achat_vente_stock.controller;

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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.itu.achat_vente_stock.service.AchatService;
import com.itu.achat_vente_stock.service.FournisseurService;
import com.itu.achat_vente_stock.service.OffreService;

@Controller
@RequestMapping("/achats/fournisseurs")
public class FournisseurController {

        private final FournisseurService fournisseurs;
    private final AchatService achats;
    private final OffreService offres;

    public FournisseurController(FournisseurService fournisseurs, AchatService achats, OffreService offres) {
        this.fournisseurs = fournisseurs;
        this.achats = achats;
        this.offres = offres;
    }

    // Exécuté avant chaque méthode : même contrôle que AchatController (Personne 2).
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

    @GetMapping
    public String liste(Model model) {
        model.addAttribute("fournisseurs", fournisseurs.lister());
        return "fournisseurs";
    }

    @GetMapping({"/nouveau", "/{id}/modifier"})
    public String formulaire(@PathVariable(required = false) Integer id, Model model) {
        if (id == null) {
            renseignerFormulaire(model, null, "", "", "", "");
        } else {
            var f = fournisseurs.fournisseur(id);
            renseignerFormulaire(model, id, f.getNom(), f.getTelephone(), f.getEmail(), f.getAdresse());
        }
        return "fournisseur-form";
    }

    @PostMapping({"", "/{id}"})
    public String enregistrer(@PathVariable(required = false) Integer id,
                              @RequestParam(defaultValue = "") String nom,
                              @RequestParam(defaultValue = "") String telephone,
                              @RequestParam(defaultValue = "") String email,
                              @RequestParam(defaultValue = "") String adresse,
                              Model model, RedirectAttributes redirect) {
        try {
            fournisseurs.enregistrer(id, nom, telephone, email, adresse);
        } catch (IllegalArgumentException exception) {
            model.addAttribute("erreur", exception.getMessage());
            renseignerFormulaire(model, id, nom, telephone, email, adresse);
            return "fournisseur-form";
        }
        redirect.addFlashAttribute("message", id == null ? "Fournisseur créé." : "Fournisseur modifié.");
        return "redirect:/achats/fournisseurs";
    }

    @PostMapping("/{id}/etat")
    public String changerEtat(@PathVariable int id, @RequestParam boolean actif, RedirectAttributes redirect) {
        fournisseurs.changerEtat(id, actif);
        redirect.addFlashAttribute("message", actif ? "Fournisseur réactivé." : "Fournisseur désactivé.");
        return "redirect:/achats/fournisseurs";
    }

    private void renseignerFormulaire(Model model, Integer id, String nom, String telephone,
                                      String email, String adresse) {
        model.addAttribute("idFournisseur", id);
        model.addAttribute("nom", nom);
        model.addAttribute("telephone", telephone);
        model.addAttribute("email", email);
        model.addAttribute("adresse", adresse);
    }

        // ===== Offres d'un fournisseur (étape 5) =====

    @GetMapping({"/{id}/offres", "/{id}/offres/{offreId}/modifier"})
    public String offres(@PathVariable int id, @PathVariable(required = false) Integer offreId, Model model) {
        if (offreId == null) {
            renseignerOffres(model, id, null, null, "", "", "", "");
        } else {
            var o = offres.offre(id, offreId);
            renseignerOffres(model, id, offreId, o.getProduit().getId(),
                    o.getPrixUnitaire().toPlainString(), String.valueOf(o.getDelaiLivraisonJours()),
                    String.valueOf(o.getDelaiPaiementJours()),
                    o.getConditionsPaiement() == null ? "" : o.getConditionsPaiement());
        }
        return "fournisseur-offres";
    }

    @PostMapping({"/{id}/offres", "/{id}/offres/{offreId}"})
    public String enregistrerOffre(@PathVariable int id, @PathVariable(required = false) Integer offreId,
                                   @RequestParam(required = false) Integer produitId,
                                   @RequestParam(defaultValue = "") String prix,
                                   @RequestParam(defaultValue = "") String livraison,
                                   @RequestParam(defaultValue = "") String paiement,
                                   @RequestParam(defaultValue = "") String conditions,
                                   Model model, RedirectAttributes redirect) {
        try {
            offres.enregistrer(id, offreId, produitId, prix, livraison, paiement, conditions);
        } catch (IllegalArgumentException exception) {
            model.addAttribute("erreur", exception.getMessage());
            renseignerOffres(model, id, offreId, produitId, prix, livraison, paiement, conditions);
            return "fournisseur-offres";
        }
        redirect.addFlashAttribute("message", offreId == null ? "Offre ajoutée." : "Offre modifiée.");
        return "redirect:/achats/fournisseurs/" + id + "/offres";
    }

    @PostMapping("/{id}/offres/{offreId}/supprimer")
    public String supprimerOffre(@PathVariable int id, @PathVariable int offreId, RedirectAttributes redirect) {
        try {
            offres.supprimer(id, offreId);
            redirect.addFlashAttribute("message", "Offre supprimée.");
        } catch (IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
        }
        return "redirect:/achats/fournisseurs/" + id + "/offres";
    }

    private void renseignerOffres(Model model, int id, Integer offreId, Integer produitId, String prix,
                                  String livraison, String paiement, String conditions) {
        var fournisseur = fournisseurs.fournisseur(id);
        model.addAttribute("fournisseur", fournisseur);
        model.addAttribute("offres", offres.offresDuFournisseur(id));
        model.addAttribute("produitsDisponibles", offres.produitsSansOffre(id));
        model.addAttribute("offreEnCours", offreId == null ? null : offres.offre(id, offreId));
        model.addAttribute("idOffre", offreId);
        model.addAttribute("produitId", produitId);
        model.addAttribute("prix", prix);
        model.addAttribute("livraison", livraison);
        model.addAttribute("paiement", paiement);
        model.addAttribute("conditions", conditions);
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