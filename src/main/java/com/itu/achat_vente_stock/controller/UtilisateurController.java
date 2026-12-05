package com.itu.achat_vente_stock.controller;

import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.server.ResponseStatusException;

import com.itu.achat_vente_stock.service.UtilisateurService;

@Controller
public class UtilisateurController {

    private final UtilisateurService utilisateurService;

    public UtilisateurController(UtilisateurService utilisateurService) {
        this.utilisateurService = utilisateurService;
    }

    @GetMapping("/")
    public String accueil() {
        return "redirect:/login";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    // shortcut: formulaires sans protection CSRF, la rétablir avant une mise en ligne.
    @PostMapping("/login")
    public String connexion(@RequestParam(defaultValue = "") String email,
                            @RequestParam(defaultValue = "") String motDePasse,
                            HttpServletRequest request) {
        var utilisateur = utilisateurService.authentifier(email, motDePasse).orElse(null);
        if (utilisateur == null) {
            return "redirect:/login?erreur";
        }

        var session = request.getSession();
        request.changeSessionId();
        session.setAttribute("utilisateurId", utilisateur.getId());
        session.setAttribute("role", utilisateur.getRole().getNom());
        session.setAttribute("jetonAchat", UUID.randomUUID().toString());
        return "redirect:/utilisateur/" + utilisateur.getId();
    }

    @GetMapping("/utilisateur/{id}")
    public String details(@PathVariable Integer id,
                          @SessionAttribute(name = "utilisateurId", required = false) Integer utilisateurId,
                          Model model) {
        if (utilisateurId == null) {
            return "redirect:/login";
        }
        if (!utilisateurId.equals(id)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        model.addAttribute("utilisateur", utilisateurService.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "utilisateur";
    }

    @PostMapping("/logout")
    public String deconnexion(HttpSession session) {
        session.invalidate();
        return "redirect:/login";
    }

}
