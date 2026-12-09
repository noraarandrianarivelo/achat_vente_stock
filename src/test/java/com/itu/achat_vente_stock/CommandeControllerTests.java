package com.itu.achat_vente_stock;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.itu.achat_vente_stock.controller.SuiviAchatController;
import com.itu.achat_vente_stock.repository.CommandeRepository.BonCommande;
import com.itu.achat_vente_stock.repository.CommandeRepository.Commande;
import com.itu.achat_vente_stock.service.SuiviAchatService;

@WebMvcTest(SuiviAchatController.class)
class CommandeControllerTests {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SuiviAchatService suivi;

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
}
