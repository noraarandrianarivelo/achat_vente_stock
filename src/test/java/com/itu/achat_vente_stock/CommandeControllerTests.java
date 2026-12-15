package com.itu.achat_vente_stock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.itu.achat_vente_stock.controller.SuiviAchatController;
import com.itu.achat_vente_stock.repository.CommandeRepository.BonCommande;
import com.itu.achat_vente_stock.repository.CommandeRepository.BonRetour;
import com.itu.achat_vente_stock.repository.CommandeRepository.Commande;
import com.itu.achat_vente_stock.repository.CommandeRepository.Facture;
import com.itu.achat_vente_stock.repository.CommandeRepository.StatutPaiement;
import com.itu.achat_vente_stock.service.PropositionService;
import com.itu.achat_vente_stock.repository.CommandeRepository.Reception;
import com.itu.achat_vente_stock.service.SuiviAchatService;
import com.itu.achat_vente_stock.service.FactureMailService;

@WebMvcTest(SuiviAchatController.class)
class CommandeControllerTests {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SuiviAchatService suivi;

    @MockitoBean
    private FactureMailService mails;

    @Test
    void chaqueFacturePossedeSesActionsPdfEtEmail() throws Exception {
        when(suivi.factures()).thenReturn(List.of(
                new Facture(42, "FAC-42", "BC-1", "Papier", 10, new BigDecimal("8"), new BigDecimal("96000.00"),
                        LocalDate.of(2026, 12, 10), StatutPaiement.AUTORISE, new BigDecimal("8"),
                        new BigDecimal("96000.00"), null, new BigDecimal("2"), new BigDecimal("12000.00"), BigDecimal.ZERO),
                new Facture(43, "FAC-43", "BC-2", null, null, null, new BigDecimal("1000.00"),
                        LocalDate.of(2026, 12, 9), StatutPaiement.HISTORIQUE, BigDecimal.ZERO,
                        BigDecimal.ZERO, null, BigDecimal.ZERO, null, BigDecimal.ZERO)));

        mvc.perform(get("/suivi-achats/factures").sessionAttr("utilisateurId", 5)
                        .sessionAttr("role", PropositionService.ROLE_FINANCE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/suivi-achats/factures/42/pdf\"")))
                .andExpect(content().string(containsString("href=\"/suivi-achats/factures/43/pdf\"")))
                .andExpect(content().string(containsString("href=\"/suivi-achats/factures/42/email\"")))
                .andExpect(content().string(containsString("href=\"/suivi-achats/factures/43/email\"")))
                .andExpect(content().string(containsString("aria-label=\"Partager par email la facture FAC-42\"")))
                .andExpect(content().string(containsString("aria-label=\"Partager par email la facture FAC-43\"")))
                .andExpect(content().string(containsString("aria-label=\"Exporter en PDF la facture FAC-42\"")))
                .andExpect(content().string(containsString("aria-label=\"Exporter en PDF la facture FAC-43\"")));
        verify(suivi).verifierRole(5, PropositionService.ROLE_FINANCE);
    }

    @Test
    void exportPdfTelechargeLaFactureDemandee() throws Exception {
        byte[] pdf = "%PDF-1.4 test".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        when(suivi.facturePdf(5, 42)).thenReturn(pdf);

        mvc.perform(get("/suivi-achats/factures/42/pdf").sessionAttr("utilisateurId", 5))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(content().bytes(pdf))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"facture-42.pdf\""))
                .andExpect(header().string("Cache-Control", "no-store"));
        verify(suivi).facturePdf(5, 42);
    }

    @Test
    void exportPdfRespecteConnexionDroitsEtFactureIntrouvable() throws Exception {
        mvc.perform(get("/suivi-achats/factures/42/pdf")).andExpect(redirectedUrl("/login"));
        doThrow(new SecurityException("Accès interdit.")).when(suivi).facturePdf(4, 42);
        mvc.perform(get("/suivi-achats/factures/42/pdf").sessionAttr("utilisateurId", 4))
                .andExpect(status().isForbidden());
        when(suivi.facturePdf(5, 999)).thenThrow(new NoSuchElementException("Facture introuvable."));
        mvc.perform(get("/suivi-achats/factures/999/pdf").sessionAttr("utilisateurId", 5))
                .andExpect(status().isNotFound());
    }

    @Test
    void partageEmailAfficheUnMessageModifiableEtLaPieceJointeSansEnvoyer() throws Exception {
        when(suivi.facture(5, 42)).thenReturn(factureEmail());

        mvc.perform(get("/suivi-achats/factures/42/email").sessionAttr("utilisateurId", 5)
                        .sessionAttr("role", PropositionService.ROLE_FINANCE).sessionAttr("jetonAchat", "csrf"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/suivi-achats/factures/42/email\"")))
                .andExpect(content().string(containsString("type=\"email\"")))
                .andExpect(content().string(containsString("name=\"jeton\" value=\"csrf\"")))
                .andExpect(content().string(containsString("Veuillez trouver ci-joint la facture FAC-42 pour la commande BC-1.")))
                .andExpect(content().string(containsString("facture-42.pdf")))
                .andExpect(content().string(containsString("Confirmer et envoyer")));
        verifyNoInteractions(mails);
    }

    @Test
    void confirmationEmailEnvoieLaFactureEtRedirigeAvecUnSucces() throws Exception {
        var facture = factureEmail();
        when(suivi.facture(5, 42)).thenReturn(facture);

        mvc.perform(post("/suivi-achats/factures/42/email").sessionAttr("utilisateurId", 5)
                        .sessionAttr("jetonAchat", "csrf").param("jeton", "csrf")
                        .param("destinataire", "client@example.com").param("contenu", "Voici votre facture personnalisée."))
                .andExpect(redirectedUrl("/suivi-achats/factures"))
                .andExpect(flash().attribute("message", "Facture envoyée par email à client@example.com."));
        verify(mails).envoyer(facture, "client@example.com", "Voici votre facture personnalisée.");
    }

    @Test
    void emailInvalideOuErreurSmtpConserveLeBrouillonSansAnnoncerDeSucces() throws Exception {
        var facture = factureEmail();
        when(suivi.facture(5, 42)).thenReturn(facture);
        for (RuntimeException erreur : List.of(new IllegalArgumentException("Adresse invalide."),
                new IllegalStateException("Envoi impossible."))) {
            doThrow(erreur).when(mails).envoyer(facture, "client@example.com", "<b>Mon message</b>");
            mvc.perform(post("/suivi-achats/factures/42/email").sessionAttr("utilisateurId", 5)
                            .sessionAttr("jetonAchat", "csrf").param("jeton", "csrf")
                            .param("destinataire", "client@example.com").param("contenu", "<b>Mon message</b>"))
                    .andExpect(status().isOk())
                    .andExpect(model().attribute("erreur", erreur.getMessage()))
                    .andExpect(model().attribute("destinataire", "client@example.com"))
                    .andExpect(model().attribute("contenu", "<b>Mon message</b>"))
                    .andExpect(content().string(containsString("&lt;b&gt;Mon message&lt;/b&gt;")))
                    .andExpect(flash().attributeCount(0));
        }
    }

    @Test
    void partageEmailExigeConnexionRoleFinanceJetonEtFactureExistante() throws Exception {
        mvc.perform(get("/suivi-achats/factures/42/email")).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/suivi-achats/factures/42/email")).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/suivi-achats/factures/42/email").sessionAttr("utilisateurId", 5)
                        .sessionAttr("jetonAchat", "csrf")).andExpect(status().isForbidden());
        mvc.perform(post("/suivi-achats/factures/42/email").sessionAttr("utilisateurId", 5)
                        .sessionAttr("jetonAchat", "csrf").param("jeton", "incorrect"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(suivi);
        when(suivi.facture(4, 42)).thenThrow(new SecurityException("Accès interdit."));
        when(suivi.facture(5, 999)).thenThrow(new NoSuchElementException("Facture introuvable."));
        mvc.perform(get("/suivi-achats/factures/42/email").sessionAttr("utilisateurId", 4))
                .andExpect(status().isForbidden());
        mvc.perform(post("/suivi-achats/factures/42/email").sessionAttr("utilisateurId", 4)
                        .sessionAttr("jetonAchat", "csrf").param("jeton", "csrf"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/suivi-achats/factures/999/email").sessionAttr("utilisateurId", 5))
                .andExpect(status().isNotFound());
        mvc.perform(post("/suivi-achats/factures/999/email").sessionAttr("utilisateurId", 5)
                        .sessionAttr("jetonAchat", "csrf").param("jeton", "csrf"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(mails);
    }

    private Facture factureEmail() {
        return new Facture(42, "FAC-42", "BC-1", null, null, null, new BigDecimal("1000.00"),
                LocalDate.of(2026, 12, 9), StatutPaiement.HISTORIQUE, BigDecimal.ZERO,
                BigDecimal.ZERO, null, BigDecimal.ZERO, null, BigDecimal.ZERO);
    }

    @Test
    void afficheLesBonsDeCommandeApprouvesAuMagasinier() throws Exception {
        when(suivi.bonsCommande()).thenReturn(List.of(new BonCommande(1, "BC-1",
                LocalDateTime.of(2026, 12, 9, 10, 30), "Fournisseur A", "Papier", "paquet",
                new BigDecimal("2.500"), new BigDecimal("1200.00"), new BigDecimal("3000.00"),
                7, "EN_ATTENTE_RECEPTION")));

        mvc.perform(get("/suivi-achats/commandes").sessionAttr("utilisateurId", 4)
                        .sessionAttr("role", "MAGASINIER"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BC-1")))
                .andExpect(content().string(containsString("Fournisseur A")))
                .andExpect(content().string(containsString("Papier")))
                .andExpect(content().string(containsString("2.5 paquet")))
                .andExpect(content().string(containsString("En attente de réception")));

        verify(suivi).verifierRole(4, SuiviAchatService.ROLE_MAGASINIER);
        verify(suivi).bonsCommande();
    }

    @Test
    void afficheUniquementLesCommandesAvecResteALivrer() throws Exception {
        when(suivi.commandesAvecResteALivrer()).thenReturn(List.of(
                new Commande(1, "BC-1", "Fournisseur A", 10, "Papier", "paquet",
                        new BigDecimal("2.500"), new BigDecimal("1.000"), false)));

        mvc.perform(get("/suivi-achats/receptions").sessionAttr("utilisateurId", 4)
                        .sessionAttr("role", "MAGASINIER"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BC-1")))
                .andExpect(content().string(containsString("Fournisseur A")))
                .andExpect(content().string(containsString("Papier")))
                .andExpect(content().string(containsString("2.5 paquet")))
                .andExpect(content().string(containsString("1.5 paquet")));

        verify(suivi).verifierRole(4, SuiviAchatService.ROLE_MAGASINIER);
        verify(suivi).commandesAvecResteALivrer();
    }

    @Test
    void afficheLesReceptionsAvecEtat() throws Exception {
        var date = LocalDateTime.of(2026, 12, 9, 11, 30);
        when(suivi.receptions()).thenReturn(List.of(
                new Reception(1, "BC-1", "Papier", "paquet", date,
                        new BigDecimal("2.500"), new BigDecimal("2.500"), BigDecimal.ZERO,
                        "Julie", "Livraison conforme", 10, 10,
                        new BigDecimal("5.000"), new BigDecimal("5.000")),
                new Reception(2, "BC-2", "Ciseaux", "boîte", date,
                        new BigDecimal("1.500"), new BigDecimal("1.000"), new BigDecimal("0.500"),
                        "Julie", "Article conforme mais quantité refusée", 5, 5,
                        new BigDecimal("3.000"), new BigDecimal("1.000")),
                new Reception(3, "BC-3", "Autre article", null, date,
                        new BigDecimal("3.000"), BigDecimal.ZERO, new BigDecimal("3.000"),
                        "Julie", "Article non conforme", null, 20,
                        new BigDecimal("5.000"), BigDecimal.ZERO),
                new Reception(4, "BC-4", "Papier", "ramette", date,
                        BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE,
                        "Julie", "À valider", 11, 11, BigDecimal.ONE, BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, 40, "A_VALIDER"),
                new Reception(5, "BC-5", "Papier", "ramette", date,
                        BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE,
                        "Julie", "Refusé par Achats", 11, 11, BigDecimal.ONE, BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, 50, "REFUSE")));

        mvc.perform(get("/suivi-achats/receptions/etat").sessionAttr("utilisateurId", 4)
                        .sessionAttr("role", "MAGASINIER"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BC-1")))
                .andExpect(content().string(containsString("Conforme")))
                .andExpect(content().string(containsString("BC-2")))
                .andExpect(content().string(containsString("Non conforme")))
                .andExpect(content().string(containsString("BC-3")))
                .andExpect(content().string(containsString("Bon en attente de validation")))
                .andExpect(content().string(containsString("Générer une nouvelle version")))
                .andExpect(content().string(containsString("Quantité refusée")));

        verify(suivi).verifierRole(4, SuiviAchatService.ROLE_MAGASINIER);
        verify(suivi).receptions();
    }

    @Test
    void afficheLetatDeConformiteDesReceptions() throws Exception {
        var date = LocalDateTime.of(2026, 12, 9, 11, 30);
        when(suivi.receptions()).thenReturn(List.of(
                new Reception(1, "BC-1", "Papier", "paquet", date,
                        new BigDecimal("2.500"), new BigDecimal("2.500"), BigDecimal.ZERO,
                        "Julie", "Livraison conforme", 10, 10,
                        new BigDecimal("5.000"), new BigDecimal("5.000")),
                new Reception(2, "BC-2", "Papier", "paquet", date,
                        new BigDecimal("2.000"), new BigDecimal("2.000"), BigDecimal.ZERO,
                        "Julie", "Livraison partielle", 10, 10,
                        new BigDecimal("5.000"), new BigDecimal("2.000")),
                new Reception(3, "BC-3", "Autre article", null, date,
                        new BigDecimal("1.000"), BigDecimal.ZERO, new BigDecimal("1.000"),
                        "Julie", "Article non conforme", null, 10,
                        new BigDecimal("5.000"), BigDecimal.ZERO)));

        mvc.perform(get("/suivi-achats/receptions").sessionAttr("utilisateurId", 4)
                        .sessionAttr("role", "MAGASINIER"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("État de réception")))
                .andExpect(content().string(containsString("Conforme")))
                .andExpect(content().string(containsString("Livraison partielle conforme")))
                .andExpect(content().string(containsString("Non conforme")));

        verify(suivi).verifierRole(4, SuiviAchatService.ROLE_MAGASINIER);
        verify(suivi).receptions();
    }

    @Test
    void acheteurConsulteLesRetoursEnAttenteEtLeurDecision() throws Exception {
        when(suivi.verifierAccesBonsRetour(6)).thenReturn("ACHETEUR");
        when(suivi.bonsRetour()).thenReturn(List.of(new BonRetour(12, "BRT-12", 8,
                "BC-4", "Fournisseur A", "Souris USB", "piece", new BigDecimal("2"),
                "Deux souris défectueuses", LocalDateTime.of(2026, 12, 10, 9, 0), "Julie",
                "A_VALIDER", null, null, null, null, null, null)));

        mvc.perform(get("/suivi-achats/retours").sessionAttr("utilisateurId", 6)
                        .sessionAttr("role", "ACHETEUR"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BRT-12")))
                .andExpect(content().string(containsString("À valider par Achats")))
                .andExpect(content().string(containsString("Approuver")));

        verify(suivi).verifierAccesBonsRetour(6);
        verify(suivi).bonsRetour();
    }

    @Test
    void acheteurPeutSoumettreSaDecision() throws Exception {
        mvc.perform(post("/suivi-achats/retours/12/decision")
                        .sessionAttr("utilisateurId", 6)
                        .sessionAttr("role", "ACHETEUR")
                        .sessionAttr("jetonAchat", "token")
                        .param("jeton", "token")
                        .param("decision", "APPROUVE")
                        .param("motif", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/suivi-achats/retours"));

        verify(suivi).deciderBonRetour(6, 12, "APPROUVE", "");
    }

    @Test
    void magasinierPeutConfirmerLeRetourEffectue() throws Exception {
        mvc.perform(post("/suivi-achats/retours/12/confirmer")
                        .sessionAttr("utilisateurId", 4)
                        .sessionAttr("role", "MAGASINIER")
                        .sessionAttr("jetonAchat", "token")
                        .param("jeton", "token"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/suivi-achats/retours"));

        verify(suivi).confirmerRetourEffectue(4, 12);
    }
}
