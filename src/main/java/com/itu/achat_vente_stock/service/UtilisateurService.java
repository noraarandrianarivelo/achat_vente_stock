package com.itu.achat_vente_stock.service;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import com.itu.achat_vente_stock.entities.Utilisateur;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;

@Service
public class UtilisateurService {

    private final UtilisateurRepository utilisateurs;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public UtilisateurService(UtilisateurRepository utilisateurs) {
        this.utilisateurs = utilisateurs;
    }

    public Optional<Utilisateur> authentifier(String email, String motDePasse) {
        email = email.strip();
        if (email.isBlank() || email.length() > 150 || motDePasse.isBlank()
                || motDePasse.getBytes(StandardCharsets.UTF_8).length > 72) {
            return Optional.empty();
        }

        var utilisateur = utilisateurs.findByEmail(email);
        if (utilisateur.isEmpty()
                || !passwordEncoder.matches(motDePasse, utilisateur.get().getMotDePasseHash())) {
            return Optional.empty();
        }
        return utilisateur;
    }

    public Optional<Utilisateur> findById(Integer id) {
        return utilisateurs.findById(id);
    }
}
