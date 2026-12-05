package com.itu.achat_vente_stock.controller;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.server.ResponseStatusException;

import com.itu.achat_vente_stock.service.BesoinService;

@Controller
public class BesoinController {

    private final BesoinService besoinService;

    public BesoinController(BesoinService besoinService) {
        this.besoinService = besoinService;
    }

    @GetMapping("/besoins/en-attente")
    public String enAttente(@SessionAttribute(name = "utilisateurId", required = false) Integer utilisateurId,
                            Model model) {
        if (utilisateurId == null) {
            return "redirect:/login";
        }
        try {
            model.addAttribute("besoins", besoinService.listerEnAttente(utilisateurId));
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage());
        }
        return "besoins-attente";
    }

    @GetMapping("/besoins/nouveau")
    public String formulaire(@SessionAttribute(name = "utilisateurId", required = false) Integer utilisateurId,
                             Model model) {
        if (utilisateurId == null) {
            return "redirect:/login";
        }
        model.addAttribute("produits", besoinService.listerProduits(utilisateurId));
        return "besoin-form";
    }

    @PostMapping("/besoins")
    public String creer(@SessionAttribute(name = "utilisateurId", required = false) Integer utilisateurId,
                        @RequestParam(required = false) Integer produitId,
                        @RequestParam(required = false) BigDecimal quantite,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateSouhaitee,
                        @RequestParam(defaultValue = "") String motifDemande,
                        Model model) {
        if (utilisateurId == null) {
            return "redirect:/login";
        }
        try {
            besoinService.creer(utilisateurId, produitId, quantite, dateSouhaitee, motifDemande);
            return "redirect:/besoins/nouveau?cree";
        } catch (IllegalArgumentException exception) {
            model.addAttribute("erreur", exception.getMessage());
            model.addAttribute("produitId", produitId);
            model.addAttribute("quantite", quantite);
            model.addAttribute("dateSouhaitee", dateSouhaitee);
            model.addAttribute("motifDemande", motifDemande);
            return formulaire(utilisateurId, model);
        }
    }
}
