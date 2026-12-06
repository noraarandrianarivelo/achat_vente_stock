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

import com.itu.achat_vente_stock.service.PropositionService;

@Controller
@RequestMapping("/direction/propositions")
public class DirectionController {

    private final PropositionService propositions;

    public DirectionController(PropositionService propositions) {
        this.propositions = propositions;
    }

    @ModelAttribute
    void verifierAcces(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute("utilisateurId") instanceof Integer utilisateurId)) {
            throw new ConnexionRequise();
        }
        propositions.verifierDirection(utilisateurId);
        if ("POST".equals(request.getMethod())) {
            var jeton = session.getAttribute("jetonAchat");
            if (jeton == null || !jeton.equals(request.getParameter("jeton"))) {
                throw new SecurityException("Formulaire expiré. Rechargez la page.");
            }
        }
    }

    @GetMapping
    public String liste(Model model) {
        model.addAttribute("propositions", propositions.aValiderParDirection());
        return "direction-propositions";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable int id, Model model) {
        var proposition = propositions.proposition(id);
        model.addAttribute("proposition", proposition);
        model.addAttribute("resultat", propositions.comparaisonPour(proposition));
        return "direction-proposition";
    }

    @PostMapping("/{id}/valider")
    public String valider(@PathVariable int id, @SessionAttribute("utilisateurId") int utilisateurId,
                          RedirectAttributes redirect) {
        try {
            propositions.validerParDirection(id, utilisateurId);
            redirect.addFlashAttribute("message", "Proposition validée : elle part en validation financière.");
        } catch (IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
        }
        return "redirect:/direction/propositions";
    }

    @PostMapping("/{id}/refuser")
    public String refuser(@PathVariable int id, @SessionAttribute("utilisateurId") int utilisateurId,
                          @RequestParam(defaultValue = "") String motif, RedirectAttributes redirect) {
        try {
            propositions.refuserParDirection(id, utilisateurId, motif);
            redirect.addFlashAttribute("message", "Proposition refusée : le besoin retourne au service Achats.");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
            return "redirect:/direction/propositions/" + id;
        }
        return "redirect:/direction/propositions";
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