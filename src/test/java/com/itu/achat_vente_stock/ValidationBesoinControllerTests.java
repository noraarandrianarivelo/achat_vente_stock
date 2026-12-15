package com.itu.achat_vente_stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import com.itu.achat_vente_stock.controller.BesoinController;
import com.itu.achat_vente_stock.entities.Besoin;
import com.itu.achat_vente_stock.entities.Departement;
import com.itu.achat_vente_stock.entities.Produit;
import com.itu.achat_vente_stock.entities.Role;
import com.itu.achat_vente_stock.entities.Utilisateur;
import com.itu.achat_vente_stock.entities.ValidationBesoin;
import com.itu.achat_vente_stock.repository.BesoinRepository;
import com.itu.achat_vente_stock.repository.ProduitRepository;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;
import com.itu.achat_vente_stock.repository.ValidationBesoinRepository;
import com.itu.achat_vente_stock.service.BesoinService;
import com.itu.achat_vente_stock.service.BesoinMailService;

@WebMvcTest(BesoinController.class)
@Import(BesoinService.class)
class ValidationBesoinControllerTests {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BesoinRepository besoins;

    @MockitoBean
    private ProduitRepository produits;

    @MockitoBean
    private UtilisateurRepository utilisateurs;

    @MockitoBean
    private ValidationBesoinRepository validations;

    @MockitoBean
    private BesoinMailService mails;

    private final Departement departement = new Departement(2, "IT");
    private final Utilisateur demandeur = new Utilisateur(1, "Jean", "jean@test.com", "hash",
            departement, new Role(1, "EMPLOYE"));
    private final Utilisateur chef = new Utilisateur(2, "Paul", "paul@test.com", "hash",
            departement, new Role(2, "CHEF_DEPARTEMENT"));
    private final Besoin besoin = new Besoin(demandeur, new Produit(4, "Papier", "paquet", false),
            new BigDecimal("2.500"), LocalDate.of(2026, 12, 20), "Documents du service");

    @BeforeEach
    void donnees() {
        ReflectionTestUtils.setField(besoin, "id", 7);
        when(utilisateurs.findById(1)).thenReturn(Optional.of(demandeur));
        when(utilisateurs.findById(2)).thenReturn(Optional.of(chef));
        when(utilisateurs.findById(3)).thenReturn(Optional.of(new Utilisateur(3, "Lucas", "lucas@test.com", "hash",
                new Departement(3, "Finance"), new Role(2, "CHEF_DEPARTEMENT"))));
        when(besoins.findById(7)).thenReturn(Optional.of(besoin));
        when(besoins.findByIdForUpdate(7)).thenReturn(Optional.of(besoin));
    }

    @Test
    void ficheAfficheLesDetailsEtLeFormulaire() throws Exception {
        mvc.perform(get("/besoins/7").sessionAttr("utilisateurId", 2).sessionAttr("role", "CHEF_DEPARTEMENT"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Jean")))
                .andExpect(content().string(containsString("IT")))
                .andExpect(content().string(containsString("Papier")))
                .andExpect(content().string(containsString("2.500 paquet")))
                .andExpect(content().string(containsString("20/12/2026")))
                .andExpect(content().string(containsString("Documents du service")))
                .andExpect(content().string(containsString("action=\"/besoins/7/validation\"")))
                .andExpect(content().string(containsString("Accepter")))
                .andExpect(content().string(containsString("Refuser")));
        verifyNoInteractions(validations);
    }

    @Test
    void acceptationSansMotifCreeUneSeuleValidationEtMetAJourLeStatut() throws Exception {
        mvc.perform(post("/besoins/7/validation").sessionAttr("utilisateurId", 2)
                        .param("decision", "APPROUVE").param("validateurId", "99")
                        .param("besoinId", "99").param("dateValidation", "2000-01-01T00:00:00"))
                .andExpect(redirectedUrl("/besoins/en-attente?traite"));
        assertThat(besoin.getStatut()).isEqualTo("APPROUVE");

        mvc.perform(post("/besoins/7/validation").sessionAttr("utilisateurId", 2).param("decision", "REFUSE")
                        .param("motif", "Deuxième décision"))
                .andExpect(status().isConflict());
        var capture = ArgumentCaptor.forClass(ValidationBesoin.class);
        verify(validations).save(capture.capture());
        assertThat(capture.getValue().getBesoin()).isSameAs(besoin);
        assertThat(capture.getValue().getValidateur()).isSameAs(chef);
        assertThat(capture.getValue().getDecision()).isEqualTo("APPROUVE");
        assertThat(capture.getValue().getMotif()).isEmpty();
        assertThat(besoin.getStatut()).isEqualTo("APPROUVE");
    }

    @Test
    void refusAvecMotifCreeLaValidationEtMetAJourLeStatut() throws Exception {
        mvc.perform(post("/besoins/7/validation").sessionAttr("utilisateurId", 2)
                        .param("decision", "REFUSE").param("motif", "  Budget insuffisant  "))
                .andExpect(redirectedUrl("/besoins/en-attente?traite"));
        var capture = ArgumentCaptor.forClass(ValidationBesoin.class);
        verify(validations).save(capture.capture());
        assertThat(capture.getValue().getValidateur()).isSameAs(chef);
        assertThat(capture.getValue().getDecision()).isEqualTo("REFUSE");
        assertThat(capture.getValue().getMotif()).isEqualTo("Budget insuffisant");
        assertThat(besoin.getStatut()).isEqualTo("REFUSE");
    }

    @Test
    void acceptationConserveLeMotifFacultatif() throws Exception {
        mvc.perform(post("/besoins/7/validation").sessionAttr("utilisateurId", 2)
                        .param("decision", "APPROUVE").param("motif", "  Accord du service  "))
                .andExpect(redirectedUrl("/besoins/en-attente?traite"));
        var capture = ArgumentCaptor.forClass(ValidationBesoin.class);
        verify(validations).save(capture.capture());
        assertThat(capture.getValue().getMotif()).isEqualTo("Accord du service");
    }

    @Test
    void refusSansMotifEstRefuseCoteServeur() throws Exception {
        for (String motif : new String[]{"", "   ", "\t\n", "\u2003"}) {
            mvc.perform(post("/besoins/7/validation").sessionAttr("utilisateurId", 2)
                            .param("decision", "REFUSE").param("motif", motif))
                    .andExpect(status().isOk())
                    .andExpect(model().attribute("erreur", "Le motif est obligatoire en cas de refus."))
                    .andExpect(model().attribute("decision", "REFUSE"));
        }
        verifyNoInteractions(validations);
        assertThat(besoin.getStatut()).isEqualTo("ENVOYE");
    }

    @Test
    void decisionAbsenteOuInconnueEstRefuseeEtMotifConserve() throws Exception {
        for (String decision : new String[]{"", "ACCEPTE", "ENVOYE"}) {
            mvc.perform(post("/besoins/7/validation").sessionAttr("utilisateurId", 2)
                            .param("decision", decision).param("motif", "Texte à conserver"))
                    .andExpect(status().isOk())
                    .andExpect(model().attribute("erreur", "Choisissez Accepter ou Refuser."))
                    .andExpect(content().string(containsString("Texte à conserver")));
        }
        verifyNoInteractions(validations);
        assertThat(besoin.getStatut()).isEqualTo("ENVOYE");
    }

    @Test
    void ficheEtDecisionExigentUneConnexion() throws Exception {
        mvc.perform(get("/besoins/7")).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/besoins/7/validation").param("decision", "APPROUVE"))
                .andExpect(redirectedUrl("/login"));
        verifyNoInteractions(validations, besoins, utilisateurs);
    }

    @Test
    void employeEtChefDunAutreDepartementNePeuventNiConsulterNiDecider() throws Exception {
        for (Integer utilisateurId : new Integer[]{1, 3}) {
            mvc.perform(get("/besoins/7").sessionAttr("utilisateurId", utilisateurId)
                            .sessionAttr("role", "CHEF_DEPARTEMENT"))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/besoins/7/validation").sessionAttr("utilisateurId", utilisateurId)
                            .param("decision", "APPROUVE"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(validations);
        assertThat(besoin.getStatut()).isEqualTo("ENVOYE");
    }

    @Test
    void besoinInexistantRenvoie404() throws Exception {
        mvc.perform(get("/besoins/999").sessionAttr("utilisateurId", 2)).andExpect(status().isNotFound());
        mvc.perform(post("/besoins/999/validation").sessionAttr("utilisateurId", 2).param("decision", "APPROUVE"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(validations);
    }

    @Test
    void besoinDejaTraiteNAffichePlusLeFormulaire() throws Exception {
        besoin.setStatut("REFUSE");
        mvc.perform(get("/besoins/7").sessionAttr("utilisateurId", 2))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ce besoin a déjà été traité.")))
                .andExpect(content().string(not(containsString("name=\"decision\""))));
    }
}
