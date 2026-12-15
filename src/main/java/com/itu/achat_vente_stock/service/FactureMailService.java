package com.itu.achat_vente_stock.service;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import com.itu.achat_vente_stock.repository.CommandeRepository.Facture;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;

@Service
public class FactureMailService {

    private static final Logger log = LoggerFactory.getLogger(FactureMailService.class);

    private final JavaMailSender mail;
    private final String expediteur;

    public FactureMailService(JavaMailSender mail, @Value("${app.mail.from:}") String expediteur) {
        this.mail = mail;
        this.expediteur = expediteur;
    }

    public void envoyer(Facture facture, String destinataire, String contenu) {
        destinataire = destinataire.strip();
        try {
            var adresse = new InternetAddress(destinataire, true);
            adresse.validate();
            if (destinataire.length() > 254 || destinataire.chars().anyMatch(Character::isISOControl)
                    || !destinataire.equals(adresse.getAddress())) {
                throw new AddressException();
            }
        } catch (AddressException exception) {
            throw new IllegalArgumentException("Indiquez une seule adresse email valide.");
        }
        if (contenu.isBlank() || contenu.length() > 10000) {
            throw new IllegalArgumentException("Indiquez un message de 1 à 10 000 caractères.");
        }
        if (expediteur.isBlank()) {
            throw new IllegalStateException("L’envoi d’emails n’est pas configuré. Contactez l’administrateur.");
        }

        try {
            var message = mail.createMimeMessage();
            var helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setValidateAddresses(true);
            helper.setFrom(expediteur);
            helper.setTo(destinataire);
            helper.setSubject("Facture " + facture.numero().replace('\r', ' ').replace('\n', ' '));
            helper.setText(contenu, false);
            helper.addAttachment("facture-" + facture.id() + ".pdf",
                    new ByteArrayResource(FacturePdf.generer(facture)), "application/pdf");
            mail.send(message);
        } catch (MessagingException | MailException exception) {
            log.warn("Échec de l’envoi de la facture {}", facture.id(), exception);
            throw new IllegalStateException("L’envoi n’a pas pu être confirmé. Vérifiez auprès du destinataire "
                    + "avant de réessayer ou contactez l’administrateur.", exception);
        }
    }
}
