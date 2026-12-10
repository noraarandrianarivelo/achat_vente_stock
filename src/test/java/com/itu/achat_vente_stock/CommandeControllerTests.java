package com.itu.achat_vente_stock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.itu.achat_vente_stock.controller.SuiviAchatController;
import com.itu.achat_vente_stock.repository.CommandeRepository.BonCommande;
import com.itu.achat_vente_stock.repository.CommandeRepository.Commande;
import com.itu.achat_vente_stock.repository.CommandeRepository.Reception;
import com.itu.achat_vente_stock.service.SuiviAchatService;

@WebMvcTest(SuiviAchatController.class)
class CommandeControllerTests {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SuiviAchatService suivi;

    @Test
    void receptionFactureeRedirigeVersLeTelechargementDuPdf() throws Exception {
        when(suivi.enregistrerReception(eq(4), eq(1), eq(10), eq(""), eq(new BigDecimal("10")),
                eq(null), eq(BigDecimal.ZERO), eq(""), any())).thenReturn(Optional.of(42));

        mvc.perform(post("/suivi-achats/receptions").sessionAttr("utilisateurId", 4)
                        .sessionAttr("jetonAchat", "csrf-test").param("jeton", "csrf-test")
                        .param("commandeId", "1").param("produitId", "10").param("quantiteRecue", "10")
                        .param("jetonSaisie", UUID.randomUUID().toString()))
                .andExpect(redirectedUrl("/suivi-achats/factures/42/pdf"));
    }

    @Test
    void pdfServiEnPieceJointeEtSansConnexionRedirigeVersLogin() throws Exception {
        byte[] pdf = "%PDF-test".getBytes();
        when(suivi.facturePdf(4, 42)).thenReturn(pdf);
        mvc.perform(get("/suivi-achats/factures/42/pdf").sessionAttr("utilisateurId", 4))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"facture-42.pdf\""))
                .andExpect(content().bytes(pdf));
        mvc.perform(get("/suivi-achats/factures/42/pdf")).andExpect(redirectedUrl("/login"));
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
                        new BigDecimal("5.000"), BigDecimal.ZERO)));

        mvc.perform(get("/suivi-achats/receptions/etat").sessionAttr("utilisateurId", 4)
                        .sessionAttr("role", "MAGASINIER"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BC-1")))
                .andExpect(content().string(containsString("Conforme")))
                .andExpect(content().string(containsString("BC-2")))
                .andExpect(content().string(containsString("Non conforme")))
                .andExpect(content().string(containsString("BC-3")))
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
}
