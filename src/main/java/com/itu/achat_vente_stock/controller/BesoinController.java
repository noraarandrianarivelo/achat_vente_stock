package com.itu.achat_vente_stock.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.NoSuchElementException;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.server.ResponseStatusException;

import com.itu.achat_vente_stock.service.BesoinService;
import com.itu.achat_vente_stock.service.BesoinMailService;

@Controller
public class BesoinController {

    private final BesoinService besoinService;
    private final BesoinMailService mails;

    public BesoinController(BesoinService besoinService, BesoinMailService mails) {
        this.besoinService = besoinService;
        this.mails = mails;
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

    @GetMapping("/besoins/{id}")
    public String fiche(@PathVariable Integer id,
                        @SessionAttribute(name = "utilisateurId", required = false) Integer utilisateurId,
                        Model model) {
        if (utilisateurId == null) {
            return "redirect:/login";
        }
        try {
            model.addAttribute("besoin", besoinService.detailsPourChef(utilisateurId, id));
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage());
        } catch (NoSuchElementException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        }
        return "besoin-details";
    }

    @PostMapping("/besoins/{id}/validation")
    public String valider(@PathVariable Integer id,
                          @SessionAttribute(name = "utilisateurId", required = false) Integer utilisateurId,
                          @RequestParam(defaultValue = "") String decision,
                          @RequestParam(defaultValue = "") String motif,
                          Model model) {
        if (utilisateurId == null) {
            return "redirect:/login";
        }
        try {
            besoinService.valider(utilisateurId, id, decision, motif);
            return "redirect:/besoins/en-attente?traite";
        } catch (IllegalArgumentException exception) {
            model.addAttribute("erreur", exception.getMessage());
            model.addAttribute("decision", decision);
            model.addAttribute("motif", motif);
            return fiche(id, utilisateurId, model);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage());
        } catch (NoSuchElementException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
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
            var besoin = besoinService.creer(utilisateurId, produitId, quantite, dateSouhaitee, motifDemande);
            mails.notifierChefs(besoin);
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
