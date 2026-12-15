package com.itu.achat_vente_stock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import com.itu.achat_vente_stock.entities.Besoin;
import com.itu.achat_vente_stock.entities.Departement;
import com.itu.achat_vente_stock.entities.Produit;
import com.itu.achat_vente_stock.entities.Role;
import com.itu.achat_vente_stock.entities.Utilisateur;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;
import com.itu.achat_vente_stock.service.BesoinMailService;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

class BesoinMailServiceTests {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final JavaMailSender mail = mock(JavaMailSender.class);
    private final BesoinMailService service = new BesoinMailService(utilisateurs, mail, "avs@example.com");
    private final Departement departement = new Departement(2, "IT");
    private final Role roleChef = new Role(2, "CHEF_DEPARTEMENT");
    private final Utilisateur chef = new Utilisateur(2, "Paul", "paul@example.com", "hash", departement, roleChef);
    private final Utilisateur autreChef = new Utilisateur(3, "Marie", "marie@example.com", "hash", departement, roleChef);
    private final Besoin besoin = new Besoin(
            new Utilisateur(1, "Jean", "jean@example.com", "hash", departement, new Role(1, "EMPLOYE")),
            new Produit(4, "Écran", "pièce", false), new BigDecimal("2.000"),
            LocalDate.of(2026, 12, 20), "Équiper les nouveaux postes");

    @BeforeEach
    void donnees() {
        when(mail.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
    }

    @Test
    void chaqueChefDuDepartementRecoitUnEmailIndividuelAvecLeRecapitulatif() throws Exception {
        when(utilisateurs.findByDepartementIdAndRoleNom(2, "CHEF_DEPARTEMENT"))
                .thenReturn(List.of(chef, autreChef));

        service.notifierChefs(besoin);

        verify(utilisateurs).findByDepartementIdAndRoleNom(2, "CHEF_DEPARTEMENT");
        var capture = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail, times(2)).send(capture.capture());
        var messages = capture.getAllValues();
        assertThat(messages.get(0).getAllRecipients()).extracting(Object::toString).containsExactly("paul@example.com");
        assertThat(messages.get(1).getAllRecipients()).extracting(Object::toString).containsExactly("marie@example.com");
        for (var message : messages) {
            assertThat(message.getFrom()).extracting(Object::toString).containsExactly("avs@example.com");
            assertThat(message.getSubject()).isEqualTo("[AVS] Nouveau besoin à consulter");
            assertThat(message.getContent().toString()).contains("Jean", "département IT", "Article : Écran",
                    "Quantité demandée : 2 pièce", "20/12/2026", "Équiper les nouveaux postes",
                    "Connectez-vous à AVS", "Voir les besoins en attente");
        }
    }

    @Test
    void adresseFictiveRefuseeParSmtpNeBloquePasLeChefSuivant() throws Exception {
        when(utilisateurs.findByDepartementIdAndRoleNom(2, "CHEF_DEPARTEMENT"))
                .thenReturn(List.of(chef, autreChef));
        doThrow(new MailSendException("Destinataire inconnu")).doNothing().when(mail).send(any(MimeMessage.class));

        assertDoesNotThrow(() -> service.notifierChefs(besoin));

        var capture = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail, times(2)).send(capture.capture());
        assertThat(capture.getAllValues().get(1).getAllRecipients()).extracting(Object::toString)
                .containsExactly("marie@example.com");
    }

    @Test
    void adresseInvalideOuListeDeDestinatairesNeBloquePasUneAdresseValide() throws Exception {
        var invalide = new Utilisateur(4, "Invalide", "sans-adresse", "hash", departement, roleChef);
        var plusieurs = new Utilisateur(5, "Plusieurs", "a@example.com,b@example.com", "hash", departement, roleChef);
        when(utilisateurs.findByDepartementIdAndRoleNom(2, "CHEF_DEPARTEMENT"))
                .thenReturn(List.of(invalide, plusieurs, chef));

        assertDoesNotThrow(() -> service.notifierChefs(besoin));

        var capture = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail).send(capture.capture());
        assertThat(capture.getValue().getAllRecipients()).extracting(Object::toString).containsExactly("paul@example.com");
    }

    @Test
    void aucunChefDansLeDepartementNeDeclencheAucunEmail() {
        when(utilisateurs.findByDepartementIdAndRoleNom(2, "CHEF_DEPARTEMENT")).thenReturn(List.of());

        service.notifierChefs(besoin);

        verifyNoInteractions(mail);
    }

    @Test
    void configurationSmtpAbsenteNeFaitPasEchouerLaCreation() {
        var sansConfiguration = new BesoinMailService(utilisateurs, mail, "");

        assertDoesNotThrow(() -> sansConfiguration.notifierChefs(besoin));

        verifyNoInteractions(utilisateurs, mail);
    }

    @Test
    void erreurDeRechercheDesChefsNeFaitPasEchouerLaCreation() {
        when(utilisateurs.findByDepartementIdAndRoleNom(2, "CHEF_DEPARTEMENT"))
                .thenThrow(new DataAccessResourceFailureException("Base indisponible"));

        assertDoesNotThrow(() -> service.notifierChefs(besoin));

        verifyNoInteractions(mail);
    }
}
