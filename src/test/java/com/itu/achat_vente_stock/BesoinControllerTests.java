package com.itu.achat_vente_stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.util.ReflectionTestUtils;

import com.itu.achat_vente_stock.controller.BesoinController;
import com.itu.achat_vente_stock.entities.Besoin;
import com.itu.achat_vente_stock.entities.Departement;
import com.itu.achat_vente_stock.entities.Produit;
import com.itu.achat_vente_stock.entities.Role;
import com.itu.achat_vente_stock.entities.Utilisateur;
import com.itu.achat_vente_stock.repository.BesoinRepository;
import com.itu.achat_vente_stock.repository.ProduitRepository;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;
import com.itu.achat_vente_stock.repository.ValidationBesoinRepository;
import com.itu.achat_vente_stock.service.BesoinService;
import com.itu.achat_vente_stock.service.BesoinMailService;

@WebMvcTest(BesoinController.class)
@Import(BesoinService.class)
class BesoinControllerTests {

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

    private final Produit produit = new Produit(4, "Papier", "paquet", false);
    private final Produit matierePremiere = new Produit(5, "Farine", "kg", true);
    private final Utilisateur utilisateur = new Utilisateur(1, "Jean", "jean@test.com", "hash",
            new Departement(2, "IT"), new Role(1, "EMPLOYE"));
    private final Utilisateur chef = new Utilisateur(2, "Paul", "paul@test.com", "hash",
            new Departement(2, "IT"), new Role(2, "CHEF_DEPARTEMENT"));

    @BeforeEach
    void donnees() {
        when(besoins.save(any(Besoin.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(produits.findAll(Sort.by("nom"))).thenReturn(List.of(produit, matierePremiere));
        when(produits.findByEstMatierePremiereFalse(Sort.by("nom"))).thenReturn(List.of(produit));
        when(produits.findById(4)).thenReturn(Optional.of(produit));
        when(produits.findById(5)).thenReturn(Optional.of(matierePremiere));
        when(utilisateurs.findById(1)).thenReturn(Optional.of(utilisateur));
        when(utilisateurs.findById(2)).thenReturn(Optional.of(chef));
    }

    @Test
    void visiteurSansConnexionNePeutPasCreerDeBesoin() throws Exception {
        mvc.perform(get("/besoins/nouveau")).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/besoins")).andExpect(redirectedUrl("/login"));
        verifyNoInteractions(besoins, produits, utilisateurs);
    }

    @Test
    void formulaireAfficheLesProduitsDeLaBase() throws Exception {
        mvc.perform(get("/besoins/nouveau").sessionAttr("utilisateurId", 1))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Papier (paquet)")))
                .andExpect(content().string(containsString("value=\"4\"")))
                .andExpect(content().string(not(containsString("name=\"demandeurId\""))))
                .andExpect(content().string(not(containsString("name=\"departementId\""))));
    }

    @Test
    void listeVideExpliquePourquoiLaCreationEstIndisponible() throws Exception {
        when(produits.findByEstMatierePremiereFalse(Sort.by("nom"))).thenReturn(List.of());
        mvc.perform(get("/besoins/nouveau").sessionAttr("utilisateurId", 1))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Aucun produit disponible.")))
                .andExpect(content().string(containsString("disabled=\"disabled\"")));
    }

    @Test
    void creationUtiliseLeCompteConnecteEtIgnoreLesChampsImposes() throws Exception {
        mvc.perform(post("/besoins").sessionAttr("utilisateurId", 1)
                        .param("produitId", "4").param("quantite", "2.500")
                        .param("dateSouhaitee", "2026-12-20").param("motifDemande", "  Documents du service  ")
                        .param("demandeurId", "99").param("departementId", "99")
                        .param("statut", "APPROUVE").param("dateCreation", "2000-01-01T00:00:00"))
                .andExpect(redirectedUrl("/besoins/nouveau?cree"));

        var capture = ArgumentCaptor.forClass(Besoin.class);
        verify(besoins).save(capture.capture());
        var besoin = capture.getValue();
        assertThat(besoin.getDemandeur()).isSameAs(utilisateur);
        assertThat(besoin.getDepartement()).isSameAs(utilisateur.getDepartement());
        assertThat(besoin.getProduit()).isSameAs(produit);
        assertThat(besoin.getQuantite()).isEqualByComparingTo(new BigDecimal("2.500"));
        assertThat(besoin.getDateSouhaitee()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(besoin.getMotifDemande()).isEqualTo("Documents du service");
        assertThat(besoin.getStatut()).isEqualTo("ENVOYE");
        verify(mails).notifierChefs(besoin);
    }

    @Test
    void quantitesInvalidesNeSontPasEnregistreesEtLaSaisieEstConservee() throws Exception {
        for (String quantite : new String[]{"0", "-1", "0.0001", "1000000000"}) {
            mvc.perform(post("/besoins").sessionAttr("utilisateurId", 1)
                            .param("produitId", "4").param("quantite", quantite)
                            .param("dateSouhaitee", "2026-12-20").param("motifDemande", "Documents"))
                    .andExpect(status().isOk())
                    .andExpect(model().attributeExists("erreur"))
                    .andExpect(content().string(containsString("Documents")))
                    .andExpect(content().string(containsString("2026-12-20")));
        }
        verifyNoInteractions(besoins, mails);
    }

    @Test
    void echecEnregistrementNeDeclencheAucuneNotification() {
        when(besoins.save(any(Besoin.class))).thenThrow(new DataAccessResourceFailureException("Base indisponible"));

        assertThatThrownBy(() -> mvc.perform(post("/besoins").sessionAttr("utilisateurId", 1)
                        .param("produitId", "4").param("quantite", "2")
                        .param("dateSouhaitee", "2026-12-20").param("motifDemande", "Documents")))
                .hasRootCauseInstanceOf(DataAccessResourceFailureException.class);
        verifyNoInteractions(mails);
    }

    @Test
    void champsManquantsEtMotifVideNeSontPasEnregistres() throws Exception {
        mvc.perform(post("/besoins").sessionAttr("utilisateurId", 1))
                .andExpect(status().isOk())
                .andExpect(model().attribute("erreur", "Tous les champs sont obligatoires."));
        mvc.perform(post("/besoins").sessionAttr("utilisateurId", 1)
                        .param("produitId", "4").param("quantite", "1")
                        .param("dateSouhaitee", "2026-12-20").param("motifDemande", "   "))
                .andExpect(model().attribute("erreur", "Tous les champs sont obligatoires."));
        verifyNoInteractions(besoins);
    }

    @Test
    void produitOuUtilisateurInexistantNeCreePasDeBesoin() throws Exception {
        when(produits.findById(999)).thenReturn(Optional.empty());
        mvc.perform(post("/besoins").sessionAttr("utilisateurId", 1)
                        .param("produitId", "999").param("quantite", "1")
                        .param("dateSouhaitee", "2026-12-20").param("motifDemande", "Documents"))
                .andExpect(model().attribute("erreur", "Le produit sélectionné n'existe pas."));
        when(utilisateurs.findById(999)).thenReturn(Optional.empty());
        mvc.perform(post("/besoins").sessionAttr("utilisateurId", 999)
                        .param("produitId", "4").param("quantite", "1")
                        .param("dateSouhaitee", "2026-12-20").param("motifDemande", "Documents"))
                .andExpect(model().attribute("erreur", "Utilisateur introuvable. Reconnectez-vous."));
        verifyNoInteractions(besoins);
    }

    @Test
    void formatsInvalidesSontRefuses() throws Exception {
        mvc.perform(post("/besoins").sessionAttr("utilisateurId", 1)
                        .param("produitId", "4").param("quantite", "abc")
                        .param("dateSouhaitee", "2026-12-20").param("motifDemande", "Documents"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/besoins").sessionAttr("utilisateurId", 1)
                        .param("produitId", "4").param("quantite", "1")
                        .param("dateSouhaitee", "2026-02-30").param("motifDemande", "Documents"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(besoins, utilisateurs);
    }

    @Test
    void autresDepartementsNeVoientPasEtNePeuventPasDemanderDeMatierePremiere() throws Exception {
        mvc.perform(get("/besoins/nouveau").sessionAttr("utilisateurId", 1))
                .andExpect(content().string(containsString("Papier (paquet)")))
                .andExpect(content().string(not(containsString("Farine"))));
        verify(produits).findByEstMatierePremiereFalse(Sort.by("nom"));

        mvc.perform(post("/besoins").sessionAttr("utilisateurId", 1)
                        .param("produitId", "5").param("quantite", "2")
                        .param("dateSouhaitee", "2026-12-20").param("motifDemande", "Commande directe"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("erreur", "Seul le département Achats peut demander des matières premières."));
        verifyNoInteractions(besoins);
    }

    @Test
    void departementAchatsVoitTousLesProduitsEtPeutDemanderUneMatierePremiere() throws Exception {
        var acheteur = new Utilisateur(1, "Marc", "marc@test.com", "hash",
                new Departement(4, "Achats"), new Role(1, "EMPLOYE"));
        when(utilisateurs.findById(1)).thenReturn(Optional.of(acheteur));

        mvc.perform(get("/besoins/nouveau").sessionAttr("utilisateurId", 1))
                .andExpect(content().string(containsString("Papier (paquet)")))
                .andExpect(content().string(containsString("Farine (kg)")));
        verify(produits).findAll(Sort.by("nom"));

        mvc.perform(post("/besoins").sessionAttr("utilisateurId", 1)
                        .param("produitId", "5").param("quantite", "2")
                        .param("dateSouhaitee", "2026-12-20").param("motifDemande", "Production"))
                .andExpect(redirectedUrl("/besoins/nouveau?cree"));
        var capture = ArgumentCaptor.forClass(Besoin.class);
        verify(besoins).save(capture.capture());
        assertThat(capture.getValue().getProduit()).isSameAs(matierePremiere);
        assertThat(capture.getValue().getDepartement()).isSameAs(acheteur.getDepartement());
    }

    @Test
    void listeEnAttenteReserveeAuxChefsMemeEnAccesDirect() throws Exception {
        mvc.perform(get("/besoins/en-attente")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/besoins/en-attente").sessionAttr("utilisateurId", 1).sessionAttr("role", "EMPLOYE"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/besoins/en-attente").sessionAttr("utilisateurId", 1)
                        .sessionAttr("role", "CHEF_DEPARTEMENT"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/besoins/en-attente").sessionAttr("utilisateurId", 999)
                        .sessionAttr("role", "CHEF_DEPARTEMENT"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(besoins);
    }

    @Test
    void chefConsulteLesBesoinsEnvoyesDeSonDepartement() throws Exception {
        var besoin = new Besoin(utilisateur, produit, new BigDecimal("2.500"),
                LocalDate.of(2026, 12, 20), "Documents du service");
        ReflectionTestUtils.setField(besoin, "id", 7);
        when(besoins.findByDepartementIdAndStatut(2, "ENVOYE", Sort.by("dateCreation", "id")))
                .thenReturn(List.of(besoin));

        mvc.perform(get("/besoins/en-attente").sessionAttr("utilisateurId", 2)
                        .sessionAttr("role", "CHEF_DEPARTEMENT"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Jean")))
                .andExpect(content().string(containsString("Papier")))
                .andExpect(content().string(containsString("href=\"/besoins/7\"")))
                .andExpect(content().string(containsString("2.500 paquet")))
                .andExpect(content().string(containsString("20/12/2026")))
                .andExpect(content().string(containsString("Documents du service")))
                .andExpect(content().string(containsString("ENVOYE")))
                .andExpect(content().string(not(containsString("Approuver"))))
                .andExpect(content().string(not(containsString("Refuser"))));
        verify(besoins).findByDepartementIdAndStatut(2, "ENVOYE", Sort.by("dateCreation", "id"));
    }

    @Test
    void listeEnAttenteVideAfficheUnMessage() throws Exception {
        when(besoins.findByDepartementIdAndStatut(2, "ENVOYE", Sort.by("dateCreation", "id")))
                .thenReturn(List.of());
        mvc.perform(get("/besoins/en-attente").sessionAttr("utilisateurId", 2)
                        .sessionAttr("role", "CHEF_DEPARTEMENT"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Aucun besoin en attente dans votre département.")));
    }

    @Test
    void lienEnAttenteDuFormulaireVisibleUniquementPourLeChef() throws Exception {
        mvc.perform(get("/besoins/nouveau").sessionAttr("utilisateurId", 1).sessionAttr("role", "EMPLOYE"))
                .andExpect(content().string(not(containsString("Voir les besoins en attente"))));
        mvc.perform(get("/besoins/nouveau").sessionAttr("utilisateurId", 2)
                        .sessionAttr("role", "CHEF_DEPARTEMENT"))
                .andExpect(content().string(containsString("Voir les besoins en attente")));
    }
}
