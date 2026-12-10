package com.itu.achat_vente_stock.service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.itu.achat_vente_stock.repository.CommandeRepository.Facture;
import com.itu.achat_vente_stock.repository.CommandeRepository.StatutPaiement;

public final class FacturePdf {

    private static final Charset ENCODAGE = Charset.forName("windows-1252");

    private FacturePdf() {
    }

    public static byte[] generer(Facture facture) {
        boolean historique = facture.statutPaiement() == StatutPaiement.HISTORIQUE;
        String statut = switch (facture.statutPaiement()) {
            case AUTORISE -> "Autorisé";
            case PARTIEL -> "Autorisé partiellement";
            case BLOQUE -> "Bloqué";
            case HISTORIQUE -> "Facture historique";
            case EN_ATTENTE -> "En attente de réception conforme";
        };
        var champs = new ArrayList<>(List.of("AVS - Facture fournisseur", "Facture : " + facture.numero(),
                "Commande : " + facture.commande(),
                "Date : " + facture.dateFacture().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                "Article : " + (facture.produit() == null ? "—" : facture.produit()),
                "Quantité facturée : " + nombre(facture.quantiteFacturee()),
                "Montant facturé : " + nombre(facture.montant()) + " Ar",
                "Prix facturé : " + nombre(facture.prixUnitaireFacture()) + " Ar",
                "Prix convenu : " + nombre(facture.prixUnitaireCommande()) + " Ar",
                "Quantité retournée : " + nombre(facture.quantiteRetournee()), "Paiement : " + statut,
                "Quantité autorisée : " + (historique ? "—" : nombre(facture.quantiteAutorisee())),
                "Montant autorisé : " + (historique ? "—" : nombre(facture.montantAutorise())) + " Ar",
                "Reste à livrer : " + nombre(facture.resteALivrer())));
        if (facture.motifBlocage() != null) {
            champs.add("Motif : " + facture.motifBlocage());
        }
        var lignes = new ArrayList<String>();
        for (String champ : champs) {
            champ = champ.replaceAll("[\\p{Cntrl}]", " ");
            for (int debut = 0; debut < champ.length(); debut += 76) {
                lignes.add(champ.substring(debut, Math.min(debut + 76, champ.length())));
            }
        }
        int pages = (lignes.size() + 43) / 44;
        var objets = new ArrayList<String>();
        objets.add("<< /Type /Catalog /Pages 2 0 R >>");
        objets.add("");
        // shortcut: police PDF limitée à Windows-1252, intégrer une police pour d’autres alphabets.
        objets.add("<< /Type /Font /Subtype /Type1 /BaseFont /Courier /Encoding /WinAnsiEncoding >>");
        var enfants = new StringBuilder();
        for (int page = 0; page < pages; page++) {
            int numeroPage = 4 + page * 2;
            enfants.append(numeroPage).append(" 0 R ");
            var contenu = new StringBuilder("BT /F1 11 Tf 16 TL 42 800 Td\n");
            for (String ligne : lignes.subList(page * 44, Math.min((page + 1) * 44, lignes.size()))) {
                contenu.append('(').append(ligne.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)"))
                        .append(") Tj T*\n");
            }
            contenu.append("ET\n");
            objets.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                    + "/Resources << /Font << /F1 3 0 R >> >> /Contents " + (numeroPage + 1) + " 0 R >>");
            objets.add("<< /Length " + contenu.toString().getBytes(ENCODAGE).length + " >>\nstream\n" + contenu + "endstream");
        }
        objets.set(1, "<< /Type /Pages /Kids [" + enfants + "] /Count " + pages + " >>");
        var pdf = new ByteArrayOutputStream();
        pdf.writeBytes("%PDF-1.4\n%âãÏÓ\n".getBytes(ENCODAGE));
        var positions = new ArrayList<Integer>();
        for (int i = 0; i < objets.size(); i++) {
            positions.add(pdf.size());
            pdf.writeBytes(((i + 1) + " 0 obj\n" + objets.get(i) + "\nendobj\n").getBytes(ENCODAGE));
        }
        int xref = pdf.size();
        int taille = objets.size() + 1;
        pdf.writeBytes(("xref\n0 " + taille + "\n0000000000 65535 f \n").getBytes(ENCODAGE));
        for (int position : positions) {
            pdf.writeBytes(String.format(Locale.ROOT, "%010d 00000 n \n", position).getBytes(ENCODAGE));
        }
        pdf.writeBytes(("trailer\n<< /Size " + taille + " /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n")
                .getBytes(ENCODAGE));
        return pdf.toByteArray();
    }

    private static String nombre(BigDecimal valeur) {
        return valeur == null ? "—" : valeur.stripTrailingZeros().toPlainString();
    }
}
