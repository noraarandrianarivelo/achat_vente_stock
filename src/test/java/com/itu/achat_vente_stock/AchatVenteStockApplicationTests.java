package com.itu.achat_vente_stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.itu.achat_vente_stock.controller.UtilisateurController;
import com.itu.achat_vente_stock.entities.Departement;
import com.itu.achat_vente_stock.entities.Role;
import com.itu.achat_vente_stock.entities.Utilisateur;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;
import com.itu.achat_vente_stock.service.UtilisateurService;

@WebMvcTest(UtilisateurController.class)
@Import(UtilisateurService.class)
class AchatVenteStockApplicationTests {

    @Autowired
    private MockMvc mvc;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @MockitoBean
    private UtilisateurRepository utilisateurs;

    @Test
    void accueilEtFicheSansConnexionRedirigentVersLogin() throws Exception {
        mvc.perform(get("/")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/utilisateur/1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void loginAfficheLesChamps() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"email\"")))
                .andExpect(content().string(containsString("type=\"password\"")));
        mvc.perform(get("/login?erreur"))
                .andExpect(content().string(containsString("Email ou mot de passe incorrect.")));
        mvc.perform(get("/css/style.css")).andExpect(status().isOk());
    }

    @Test
    void connexionBcryptConserveLaSessionEtAfficheUniquementSaFiche() throws Exception {
        var utilisateur = new Utilisateur(1, "Jean", "jean@test.com",
                passwordEncoder.encode("test"), new Departement(1, "IT"), new Role(1, "EMPLOYE"));
        when(utilisateurs.findByEmail("jean@test.com")).thenReturn(Optional.of(utilisateur));
        when(utilisateurs.findById(1)).thenReturn(Optional.of(utilisateur));
        var session = new MockHttpSession();
        var ancienId = session.getId();

        mvc.perform(post("/login").session(session)
                        .param("email", " jean@test.com ").param("motDePasse", "test"))
                .andExpect(redirectedUrl("/utilisateur/1"))
                .andExpect(request().sessionAttribute("utilisateurId", 1))
                .andExpect(request().sessionAttribute("role", "EMPLOYE"));
        assertThat(session.getId()).isNotEqualTo(ancienId);

        mvc.perform(get("/utilisateur/1").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Jean")))
                .andExpect(content().string(containsString("jean@test.com")))
                .andExpect(content().string(containsString("IT")))
                .andExpect(content().string(containsString("EMPLOYE")))
                .andExpect(content().string(not(containsString("Voir les besoins en attente"))))
                .andExpect(content().string(not(containsString(utilisateur.getMotDePasseHash()))));
        mvc.perform(get("/utilisateur/2").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/logout").session(session))
                .andExpect(redirectedUrl("/login"));
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get("/utilisateur/1")).andExpect(redirectedUrl("/login"));
    }

    @Test
    void mauvaisMotDePasseEtMailInconnuSontRefuses() throws Exception {
        when(utilisateurs.findByEmail("jean@test.com")).thenReturn(Optional.of(
                new Utilisateur(1, "Jean", "jean@test.com", passwordEncoder.encode("test"),
                        new Departement(1, "IT"), new Role(1, "EMPLOYE"))));
        when(utilisateurs.findByEmail("inconnu@test.com")).thenReturn(Optional.empty());

        for (String email : new String[]{"jean@test.com", "inconnu@test.com"}) {
            mvc.perform(post("/login")
                            .param("email", email).param("motDePasse", "incorrect"))
                    .andExpect(redirectedUrl("/login?erreur"))
                    .andExpect(request().sessionAttributeDoesNotExist("utilisateurId"));
        }
    }

    @Test
    void entreesVidesEtMotDePasseDepassantLaLimiteBcryptSontRefuses() throws Exception {
        for (String motDePasse : new String[]{"", " ", "é".repeat(37)}) {
            mvc.perform(post("/login")
                            .param("email", "jean@test.com").param("motDePasse", motDePasse))
                    .andExpect(redirectedUrl("/login?erreur"))
                    .andExpect(request().sessionAttributeDoesNotExist("utilisateurId"));
        }
        mvc.perform(post("/login")
                        .param("email", " ").param("motDePasse", "test"))
                .andExpect(redirectedUrl("/login?erreur"));
        verifyNoInteractions(utilisateurs);
    }

    @Test
    void chefConnecteConserveSonRoleEnSessionEtVoitLeLienDesBesoins() throws Exception {
        var chef = new Utilisateur(2, "Paul", "paul@test.com", passwordEncoder.encode("test"),
                new Departement(1, "IT"), new Role(2, "CHEF_DEPARTEMENT"));
        when(utilisateurs.findByEmail("paul@test.com")).thenReturn(Optional.of(chef));
        when(utilisateurs.findById(2)).thenReturn(Optional.of(chef));
        var session = new MockHttpSession();

        mvc.perform(post("/login").session(session)
                        .param("email", "paul@test.com").param("motDePasse", "test"))
                .andExpect(redirectedUrl("/utilisateur/2"))
                .andExpect(request().sessionAttribute("role", "CHEF_DEPARTEMENT"));
        mvc.perform(get("/utilisateur/2").session(session))
                .andExpect(content().string(containsString("Voir les besoins en attente")))
                .andExpect(content().string(containsString("href=\"/besoins/en-attente\"")));
    }

}
