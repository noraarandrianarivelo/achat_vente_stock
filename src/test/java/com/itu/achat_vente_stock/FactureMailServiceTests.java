package com.itu.achat_vente_stock;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import com.itu.achat_vente_stock.repository.CommandeRepository.Facture;
import com.itu.achat_vente_stock.repository.CommandeRepository.StatutPaiement;
import com.itu.achat_vente_stock.service.FactureMailService;
import com.itu.achat_vente_stock.service.FacturePdf;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

class FactureMailServiceTests {

    private final JavaMailSender mail = mock(JavaMailSender.class);
    private final FactureMailService service = new FactureMailService(mail, "finance@avs.test");
    private final Facture facture = new Facture(42, "FAC-42", "BC-1", null, null, null,
            new BigDecimal("1000.00"), LocalDate.of(2026, 12, 9), StatutPaiement.HISTORIQUE,
            BigDecimal.ZERO, BigDecimal.ZERO, null, BigDecimal.ZERO, null, BigDecimal.ZERO);

    @Test
    void envoieUnEmailMimeAvecLeTexteUtf8EtLePdfExactDeLaFacture() throws Exception {
        var session = Session.getInstance(new Properties());
        var message = new MimeMessage(session);
        when(mail.createMimeMessage()).thenReturn(message);
        String contenu = "Bonjour,\nVoici la facture demandée : café à régler.\nMerci !";

        service.envoyer(facture, " client@example.com ", contenu);

        verify(mail).send(message);
        var sortie = new ByteArrayOutputStream();
        message.writeTo(sortie);
        var recu = new MimeMessage(session, new ByteArrayInputStream(sortie.toByteArray()));
        assertEquals("finance@avs.test", recu.getFrom()[0].toString());
        assertEquals("client@example.com", recu.getAllRecipients()[0].toString());
        assertEquals(1, recu.getAllRecipients().length);
        assertEquals("Facture FAC-42", recu.getSubject());
        var mixte = (MimeMultipart) recu.getContent();
        assertEquals(2, mixte.getCount());
        var texte = ((MimeMultipart) mixte.getBodyPart(0).getContent()).getBodyPart(0);
        assertTrue(texte.isMimeType("text/plain"));
        assertEquals(contenu, texte.getContent().toString().replace("\r\n", "\n"));
        var pieceJointe = mixte.getBodyPart(1);
        assertEquals("facture-42.pdf", pieceJointe.getFileName());
        assertTrue(pieceJointe.isMimeType("application/pdf"));
        assertArrayEquals(FacturePdf.generer(facture), pieceJointe.getInputStream().readAllBytes());
    }

    @Test
    void refuseAdressesInvalidesMultiplesOuInjecteesAvantToutEnvoi() {
        for (String destinataire : new String[]{"", "invalide", "a@example.com,b@example.com",
                "Nom <a@example.com>", "a@example.com\r\nBcc: b@example.com", "a".repeat(255) + "@example.com"}) {
            assertThrows(IllegalArgumentException.class, () -> service.envoyer(facture, destinataire, "Bonjour"));
        }
        verifyNoInteractions(mail);
    }

    @Test
    void refuseUnMessageVideOuTropLongAvantToutEnvoi() {
        for (String contenu : new String[]{"", " \n ", "a".repeat(10001)}) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.envoyer(facture, "client@example.com", contenu));
        }
        verifyNoInteractions(mail);
    }

    @Test
    void signaleLaConfigurationManquanteSansTenterUnEnvoi() {
        var sansConfiguration = new FactureMailService(mail, "");
        var erreur = assertThrows(IllegalStateException.class,
                () -> sansConfiguration.envoyer(facture, "client@example.com", "Bonjour"));
        assertTrue(erreur.getMessage().contains("n’est pas configuré"));
        verifyNoInteractions(mail);
    }

    @Test
    void signaleUneErreurSmtpSansAnnoncerUnSucces() {
        var message = new MimeMessage(Session.getInstance(new Properties()));
        when(mail.createMimeMessage()).thenReturn(message);
        var erreurSmtp = new MailSendException("SMTP indisponible");
        doThrow(erreurSmtp).when(mail).send(message);

        var erreur = assertThrows(IllegalStateException.class,
                () -> service.envoyer(facture, "client@example.com", "Bonjour"));
        assertSame(erreurSmtp, erreur.getCause());
        verify(mail).send(message);
    }
}
