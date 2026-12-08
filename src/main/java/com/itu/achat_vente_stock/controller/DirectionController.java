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
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.itu.achat_vente_stock.entities.PropositionAchat.DecisionFinanciere;
import com.itu.achat_vente_stock.service.PropositionService;

@Controller
@RequestMapping("/direction/propositions")
public class DirectionController {

    private final PropositionService propositions;

    public DirectionController(PropositionService propositions) {
        this.propositions = propositions;
    }

    @ModelAttribute
    void verifierAcces(HttpServletRequest request, Model model) {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute("utilisateurId") instanceof Integer utilisateurId)) {
            throw new ConnexionRequise();
        }
        String role = propositions.verifierDirection(utilisateurId);
        model.addAttribute("directionFinanciere", PropositionService.ROLE_FINANCE.equals(role));
        if ("POST".equals(request.getMethod())) {
            var jeton = session.getAttribute("jetonAchat");
            if (jeton == null || !jeton.equals(request.getParameter("jeton"))) {
                throw new SecurityException("Formulaire expiré. Rechargez la page.");
            }
        }
    }

    @GetMapping
    public String liste(Model model) {
        model.addAttribute("propositions", propositions.lister());
        return "direction-propositions";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable int id, Model model) {
        var proposition = propositions.proposition(id);
        model.addAttribute("proposition", proposition);
        model.addAttribute("resultat", propositions.comparaisonPour(proposition));
        model.addAttribute("numeroCommande", propositions.numeroCommande(id));
        return "direction-proposition";
    }

    @PostMapping("/{id}/decision-financiere")
    public String deciderParFinance(@PathVariable int id, @SessionAttribute("utilisateurId") int utilisateurId,
                                    @RequestParam(required = false) DecisionFinanciere decision,
                                    @RequestParam(defaultValue = "") String motif, RedirectAttributes redirect) {
        try {
            propositions.deciderParFinance(id, utilisateurId, decision, motif);
            redirect.addFlashAttribute("message", "Décision financière enregistrée.");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
            redirect.addFlashAttribute("motifSaisi", motif);
            redirect.addFlashAttribute("decisionSaisie", decision);
        }
        return "redirect:/direction/propositions/" + id;
    }

    @PostMapping("/{id}/valider")
    public String valider(@PathVariable int id, @SessionAttribute("utilisateurId") int utilisateurId,
                          RedirectAttributes redirect) {
        try {
            String numero = propositions.validerParDirection(id, utilisateurId);
            redirect.addFlashAttribute("message", "Proposition acceptée. Bon de commande " + numero + " créé.");
        } catch (IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
        }
        return "redirect:/direction/propositions/" + id;
    }

    @PostMapping("/{id}/refuser")
    public String refuser(@PathVariable int id, @SessionAttribute("utilisateurId") int utilisateurId,
                          RedirectAttributes redirect) {
        try {
            propositions.refuserParDirection(id, utilisateurId);
            redirect.addFlashAttribute("message", "Proposition refusée. Le besoin retourne au service Achats.");
        } catch (IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
        }
        return "redirect:/direction/propositions/" + id;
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
