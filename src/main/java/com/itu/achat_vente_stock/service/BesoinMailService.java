package com.itu.achat_vente_stock.service;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import com.itu.achat_vente_stock.entities.Besoin;
import com.itu.achat_vente_stock.entities.Utilisateur;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;

import jakarta.mail.MessagingException;

@Service
public class BesoinMailService {

    private static final Logger log = LoggerFactory.getLogger(BesoinMailService.class);

    private final UtilisateurRepository utilisateurs;
    private final JavaMailSender mail;
    private final String expediteur;

    public BesoinMailService(UtilisateurRepository utilisateurs, JavaMailSender mail,
                             @Value("${app.mail.from:}") String expediteur) {
        this.utilisateurs = utilisateurs;
        this.mail = mail;
        this.expediteur = expediteur;
    }

    public void notifierChefs(Besoin besoin) {
        if (expediteur.isBlank()) {
            log.warn("Notification du besoin {} ignorée : envoi d’emails non configuré", besoin.getId());
            return;
        }
        List<Utilisateur> chefs;
        try {
            chefs = utilisateurs.findByDepartementIdAndRoleNom(besoin.getDepartement().getId(), "CHEF_DEPARTEMENT");
        } catch (DataAccessException exception) {
            log.warn("Impossible de rechercher les chefs pour le besoin {}", besoin.getId(), exception);
            return;
        }
        String contenu = """
                Bonjour,

                %s a soumis un nouveau besoin pour le département %s.

                Article : %s
                Quantité demandée : %s %s
                Date souhaitée : %s
                Motif : %s

                Connectez-vous à AVS et ouvrez « Voir les besoins en attente » pour consulter cette demande et prendre une décision.

                Cordialement,
                AVS — Gestion des besoins
                """.formatted(besoin.getDemandeur().getNom(), besoin.getDepartement().getNom(),
                besoin.getProduit().getNom(), besoin.getQuantite().stripTrailingZeros().toPlainString(),
                besoin.getProduit().getUnite(), besoin.getDateSouhaitee().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                besoin.getMotifDemande());

        // shortcut: envoi synchrone sans relance, utiliser une file persistante si une livraison garantie devient nécessaire.
        for (var chef : chefs) {
            try {
                var message = mail.createMimeMessage();
                var helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
                helper.setValidateAddresses(true);
                helper.setFrom(expediteur);
                helper.setTo(chef.getEmail());
                helper.setSubject("[AVS] Nouveau besoin à consulter");
                helper.setText(contenu, false);
                mail.send(message);
            } catch (MessagingException | MailException | IllegalArgumentException exception) {
                log.warn("Notification du besoin {} non envoyée au chef {}", besoin.getId(), chef.getId(), exception);
            }
        }
    }
}
