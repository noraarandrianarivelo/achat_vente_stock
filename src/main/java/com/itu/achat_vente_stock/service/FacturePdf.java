package com.itu.achat_vente_stock.service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.itu.achat_vente_stock.repository.CommandeRepository.BonCommande;

public final class FacturePdf {

    private static final Charset ENCODAGE = Charset.forName("windows-1252");

    private FacturePdf() {
    }

    public static byte[] generer(BonCommande bon, String numero, LocalDate date) {
        var format = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        var lignes = List.of("AVS - Facture de commande", "Facture : " + numero,
                "Date : " + date.format(format), "Commande : " + bon.numero(),
                "Date de commande : " + bon.dateCommande().toLocalDate().format(format),
                "Fournisseur : " + bon.fournisseur(), "Article : " + bon.produit(),
                "Quantité : " + bon.quantite().stripTrailingZeros().toPlainString() + " " + bon.unite(),
                "Prix unitaire : " + bon.prixUnitaire().toPlainString() + " Ar",
                "Montant total : " + bon.montantTotal().toPlainString() + " Ar",
                "Réception complète et conforme : toutes les quantités sont conservées.");
        var contenu = new StringBuilder("BT /F1 11 Tf 16 TL 42 800 Td\n");
        // shortcut: police PDF limitée aux caractères Windows-1252, intégrer une police pour d’autres alphabets.
        for (String ligne : lignes) {
            ligne = ligne.replaceAll("[\\p{Cntrl}]", " ");
            for (int debut = 0; debut < ligne.length(); debut += 76) {
                String texte = ligne.substring(debut, Math.min(debut + 76, ligne.length()))
                        .replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
                contenu.append('(').append(texte).append(") Tj T*\n");
            }
        }
        contenu.append("ET\n");
        var objets = List.of("<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                        + "/Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Courier /Encoding /WinAnsiEncoding >>",
                "<< /Length " + contenu.toString().getBytes(ENCODAGE).length + " >>\nstream\n" + contenu + "endstream");
        var pdf = new ByteArrayOutputStream();
        pdf.writeBytes("%PDF-1.4\n%âãÏÓ\n".getBytes(ENCODAGE));
        var positions = new ArrayList<Integer>();
        for (int i = 0; i < objets.size(); i++) {
            positions.add(pdf.size());
            pdf.writeBytes(((i + 1) + " 0 obj\n" + objets.get(i) + "\nendobj\n").getBytes(ENCODAGE));
        }
        int xref = pdf.size();
        pdf.writeBytes(("xref\n0 6\n0000000000 65535 f \n").getBytes(ENCODAGE));
        for (int position : positions) {
            pdf.writeBytes(String.format(Locale.ROOT, "%010d 00000 n \n", position).getBytes(ENCODAGE));
        }
        pdf.writeBytes(("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n").getBytes(ENCODAGE));
        return pdf.toByteArray();
    }
}
