package com.itu.achat_vente_stock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.itu.achat_vente_stock.repository.CommandeRepository.BonCommande;
import com.itu.achat_vente_stock.service.FacturePdf;

class FacturePdfTests {

    @Test
    void genereUnPdfAvecAccentsEchappementEtOffsetsValides() {
        var bon = new BonCommande(1, "BC-1", LocalDateTime.of(2026, 12, 9, 10, 0),
                "Société (A)\\B\n", "Café " + "é".repeat(145), "pièce", new BigDecimal("2.500"),
                new BigDecimal("1200.00"), new BigDecimal("3000.00"), 7, "RECEPTION_COMPLETE");
        var encodage = Charset.forName("windows-1252");
        byte[] pdf = FacturePdf.generer(bon, "FAC-1", LocalDate.of(2026, 12, 10));
        String texte = new String(pdf, encodage);

        assertTrue(texte.startsWith("%PDF-1.4"));
        assertTrue(texte.endsWith("%%EOF\n"));
        assertTrue(texte.contains("Société \\(A\\)\\\\B"));
        assertTrue(texte.contains("Quantité : 2.5 pièce"));
        assertTrue(texte.contains("Montant total : 3000.00 Ar"));

        int debutContenu = texte.indexOf("stream\n") + "stream\n".length();
        int finContenu = texte.indexOf("endstream");
        var longueur = Pattern.compile("/Length (\\d+)").matcher(texte);
        assertTrue(longueur.find());
        assertEquals(Integer.parseInt(longueur.group(1)),
                texte.substring(debutContenu, finContenu).getBytes(encodage).length);

        int xref = Integer.parseInt(texte.substring(texte.indexOf("startxref\n") + 10).strip().split("\n")[0]);
        assertTrue(texte.substring(xref).startsWith("xref\n"));
        String[] entrees = texte.substring(xref).split("\n");
        for (int i = 1; i <= 5; i++) {
            int position = Integer.parseInt(entrees[i + 2].substring(0, 10));
            assertTrue(texte.substring(position).startsWith(i + " 0 obj\n"));
        }
    }
}
