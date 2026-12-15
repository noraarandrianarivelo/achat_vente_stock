package com.itu.achat_vente_stock.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import com.itu.achat_vente_stock.service.FactureMailService;
import com.itu.achat_vente_stock.service.SuiviAchatService;

import jakarta.servlet.http.HttpServletRequest;

@Controller
@RequestMapping("/suivi-achats")
public class SuiviAchatController {

    private final SuiviAchatService suivi;
    private final FactureMailService mails;

    public SuiviAchatController(SuiviAchatService suivi, FactureMailService mails) {
        this.suivi = suivi;
        this.mails = mails;
    }

    @ModelAttribute
    void verifierConnexion(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute("utilisateurId") instanceof Integer)) {
            throw new ConnexionRequise();
        }
        if ("POST".equals(request.getMethod())) {
            var jeton = session.getAttribute("jetonAchat");
            if (jeton == null || !jeton.equals(request.getParameter("jeton"))) {
                throw new SecurityException("Formulaire expiré. Rechargez la page.");
            }
        }
    }

    @GetMapping("/receptions")
    public String receptions(@SessionAttribute("utilisateurId") int utilisateurId, Model model) {
        suivi.verifierRole(utilisateurId, SuiviAchatService.ROLE_MAGASINIER);
        model.addAttribute("receptions", suivi.receptions());
        model.addAttribute("commandesEnAttente", suivi.commandesAvecResteALivrer());
        return "suivi-receptions";
    }

    @GetMapping("/commandes")
    public String commandes(@SessionAttribute("utilisateurId") int utilisateurId, Model model) {
        suivi.verifierRole(utilisateurId, SuiviAchatService.ROLE_MAGASINIER);
        model.addAttribute("bonsCommande", suivi.bonsCommande());
        return "suivi-commandes";
    }

    @GetMapping("/receptions/nouveau")
    public String nouvelleReception(@SessionAttribute("utilisateurId") int utilisateurId,
                                     @RequestParam(required = false) Integer commandeId, Model model) {
        suivi.verifierRole(utilisateurId, SuiviAchatService.ROLE_MAGASINIER);
        renseignerFormulaire(model, commandeId);
        model.addAttribute("jetonSaisie", UUID.randomUUID());
        return "suivi-reception-form";
    }

    @PostMapping("/receptions")
    public String enregistrerReception(@SessionAttribute("utilisateurId") int utilisateurId,
                                        @RequestParam int commandeId, @RequestParam int produitId,
                                        @RequestParam(defaultValue = "") String articleHorsCatalogue,
                                        @RequestParam BigDecimal quantiteRecue,
                                        @RequestParam(required = false) BigDecimal quantiteAcceptee,
                                        @RequestParam(required = false, defaultValue = "0") BigDecimal quantiteQuarantaine,
                                        @RequestParam(defaultValue = "") String observation, @RequestParam UUID jetonSaisie,
                                        Model model, RedirectAttributes redirect) {
        try {
            suivi.enregistrerReception(utilisateurId, commandeId, produitId, articleHorsCatalogue,
                    quantiteRecue, quantiteAcceptee, quantiteQuarantaine, observation, jetonSaisie);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            renseignerFormulaire(model, commandeId);
            model.addAttribute("erreur", exception.getMessage());
            model.addAttribute("produitId", produitId);
            model.addAttribute("articleHorsCatalogue", articleHorsCatalogue);
            model.addAttribute("quantiteRecue", quantiteRecue.toString());
            model.addAttribute("quantiteAcceptee", quantiteAcceptee == null ? "" : quantiteAcceptee.toString());
            model.addAttribute("quantiteQuarantaine", quantiteQuarantaine.toString());
            model.addAttribute("observation", observation);
            model.addAttribute("jetonSaisie", jetonSaisie);
            return "suivi-reception-form";
        }
        redirect.addFlashAttribute("message", "Bon de réception enregistré.");
        return "redirect:/suivi-achats/receptions";
    }

    @GetMapping("/factures")
    public String factures(@SessionAttribute("utilisateurId") int utilisateurId, Model model) {
        suivi.verifierRole(utilisateurId, PropositionService.ROLE_FINANCE);
        model.addAttribute("factures", suivi.factures());
        return "suivi-factures";
    }

    @GetMapping("/factures/nouveau")
    public String nouvelleFacture(@SessionAttribute("utilisateurId") int utilisateurId,
                                   @RequestParam(required = false) Integer commandeId, Model model) {
        suivi.verifierRole(utilisateurId, PropositionService.ROLE_FINANCE);
        renseignerFormulaireFacture(model, commandeId);
        return "suivi-facture-form";
    }

    @GetMapping("/factures/{factureId}/pdf")
    public ResponseEntity<byte[]> facturePdf(@SessionAttribute("utilisateurId") int utilisateurId,
                                             @PathVariable int factureId) {
        byte[] pdf = suivi.facturePdf(utilisateurId, factureId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore())
                .header("Content-Disposition", "attachment; filename=\"facture-" + factureId + ".pdf\"")
                .body(pdf);
    }

    @GetMapping("/factures/{factureId}/email")
    public String partagerFacture(@SessionAttribute("utilisateurId") int utilisateurId,
                                   @PathVariable int factureId, Model model) {
        var facture = suivi.facture(utilisateurId, factureId);
        model.addAttribute("facture", facture);
        model.addAttribute("contenu", "Bonjour,\n\nVeuillez trouver ci-joint la facture " + facture.numero()
                + " pour la commande " + facture.commande() + ".\n\nCordialement.");
        return "suivi-facture-email";
    }

    @PostMapping("/factures/{factureId}/email")
    public String envoyerFacture(@SessionAttribute("utilisateurId") int utilisateurId,
                                  @PathVariable int factureId,
                                  @RequestParam(defaultValue = "") String destinataire,
                                  @RequestParam(defaultValue = "") String contenu,
                                  Model model, RedirectAttributes redirect) {
        var facture = suivi.facture(utilisateurId, factureId);
        try {
            mails.envoyer(facture, destinataire, contenu);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            model.addAttribute("facture", facture);
            model.addAttribute("destinataire", destinataire);
            model.addAttribute("contenu", contenu);
            model.addAttribute("erreur", exception.getMessage());
            return "suivi-facture-email";
        }
        redirect.addFlashAttribute("message", "Facture envoyée par email à " + destinataire.strip() + ".");
        return "redirect:/suivi-achats/factures";
    }

    @PostMapping("/factures")
    public String enregistrerFacture(@SessionAttribute("utilisateurId") int utilisateurId,
                                      @RequestParam int commandeId, @RequestParam int produitId,
                                      @RequestParam(defaultValue = "") String articleHorsCatalogue,
                                      @RequestParam(defaultValue = "") String numero,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFacture,
                                      @RequestParam BigDecimal quantiteFacturee, @RequestParam BigDecimal montant,
                                      Model model, RedirectAttributes redirect) {
        try {
            suivi.enregistrerFacture(utilisateurId, commandeId, produitId, articleHorsCatalogue,
                    numero, dateFacture, quantiteFacturee, montant);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            renseignerFormulaireFacture(model, commandeId);
            model.addAttribute("erreur", exception.getMessage());
            model.addAttribute("produitId", produitId);
            model.addAttribute("articleHorsCatalogue", articleHorsCatalogue);
            model.addAttribute("numero", numero);
            model.addAttribute("dateFacture", dateFacture);
            model.addAttribute("quantiteFacturee", quantiteFacturee.toString());
            model.addAttribute("montant", montant.toString());
            return "suivi-facture-form";
        }
        redirect.addFlashAttribute("message", "Facture enregistrée.");
        return "redirect:/suivi-achats/factures";
    }

    @GetMapping("/retours")
    public String retours(@SessionAttribute("utilisateurId") int utilisateurId, Model model) {
        model.addAttribute("roleRetour", suivi.verifierAccesBonsRetour(utilisateurId));
        model.addAttribute("bonsRetour", suivi.bonsRetour());
        return "suivi-retours";
    }

    @PostMapping("/retours/{bonRetourId}/decision")
    public String deciderBonRetour(@SessionAttribute("utilisateurId") int utilisateurId,
                                   @org.springframework.web.bind.annotation.PathVariable int bonRetourId,
                                   @RequestParam String decision, @RequestParam(defaultValue = "") String motif,
                                   RedirectAttributes redirect) {
        try {
            suivi.deciderBonRetour(utilisateurId, bonRetourId, decision, motif);
            redirect.addFlashAttribute("message", "Décision du service Achats enregistrée.");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
        }
        return "redirect:/suivi-achats/retours";
    }

    @PostMapping("/retours/{bonRetourId}/confirmer")
    public String confirmerRetourEffectue(@SessionAttribute("utilisateurId") int utilisateurId,
                                          @org.springframework.web.bind.annotation.PathVariable int bonRetourId,
                                          RedirectAttributes redirect) {
        try {
            suivi.confirmerRetourEffectue(utilisateurId, bonRetourId);
            redirect.addFlashAttribute("message", "Retour fournisseur confirmé.");
        } catch (IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
        }
        return "redirect:/suivi-achats/retours";
    }

    @PostMapping("/retours/{receptionId}/generer")
    public String genererBonRetour(@SessionAttribute("utilisateurId") int utilisateurId,
                                   @org.springframework.web.bind.annotation.PathVariable int receptionId,
                                   RedirectAttributes redirect) {
        try {
            String numero = suivi.genererBonRetour(utilisateurId, receptionId);
            redirect.addFlashAttribute("message", "Bon de retour " + numero + " généré.");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            redirect.addFlashAttribute("erreur", exception.getMessage());
        }
        return "redirect:/suivi-achats/retours";
    }

    @GetMapping("/receptions/etat")
    public String etatReceptions(@SessionAttribute("utilisateurId") int utilisateurId, Model model) {
        return receptions(utilisateurId, model);
    }

    private void renseignerFormulaire(Model model, Integer commandeId) {
        var commandes = suivi.commandes();
        model.addAttribute("commandes", commandes);
        model.addAttribute("produits", suivi.produits());
        model.addAttribute("commandeId", commandeId);
        commandes.stream().filter(commande -> Integer.valueOf(commande.id()).equals(commandeId)).findFirst()
                .ifPresent(commande -> model.addAttribute("produitId", commande.produitId()));
    }

    private void renseignerFormulaireFacture(Model model, Integer commandeId) {
        var commandes = suivi.commandesPourFacture();
        model.addAttribute("commandes", commandes);
        model.addAttribute("produits", suivi.produits());
        model.addAttribute("commandeId", commandeId);
        commandes.stream().filter(commande -> Integer.valueOf(commande.id()).equals(commandeId)).findFirst()
                .ifPresent(commande -> model.addAttribute("produitId", commande.produitId()));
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
