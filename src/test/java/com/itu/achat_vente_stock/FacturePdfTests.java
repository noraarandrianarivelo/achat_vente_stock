package com.itu.achat_vente_stock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.time.LocalDate;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.itu.achat_vente_stock.repository.CommandeRepository.Facture;
import com.itu.achat_vente_stock.repository.CommandeRepository.StatutPaiement;
import com.itu.achat_vente_stock.service.FacturePdf;

class FacturePdfTests {

    @Test
    void exporteLesInformationsDeLaFactureAvecAccentsEtEchappement() {
        var facture = new Facture(42, "FAC-(42)\\A\n", "BC-1", "Café", 10,
                new BigDecimal("8.000"), new BigDecimal("96000.00"), LocalDate.of(2026, 12, 10),
                StatutPaiement.BLOQUE, BigDecimal.ZERO, BigDecimal.ZERO, "Écart à vérifier",
                new BigDecimal("2.000"), new BigDecimal("12000.00"), new BigDecimal("1.000"));
        String pdf = new String(FacturePdf.generer(facture), Charset.forName("windows-1252"));

        assertTrue(pdf.contains("Facture : FAC-\\(42\\)\\\\A "));
        assertTrue(pdf.contains("Commande : BC-1"));
        assertTrue(pdf.contains("Date : 10/12/2026"));
        assertTrue(pdf.contains("Article : Café"));
        assertTrue(pdf.contains("Quantité facturée : 8"));
        assertTrue(pdf.contains("Montant facturé : 96000 Ar"));
        assertTrue(pdf.contains("Prix facturé : 12000 Ar"));
        assertTrue(pdf.contains("Prix convenu : 12000 Ar"));
        assertTrue(pdf.contains("Quantité retournée : 1"));
        assertTrue(pdf.contains("Paiement : Bloqué"));
        assertTrue(pdf.contains("Quantité autorisée : 0"));
        assertTrue(pdf.contains("Montant autorisé : 0 Ar"));
        assertTrue(pdf.contains("Reste à livrer : 2"));
        assertTrue(pdf.contains("Motif : Écart à vérifier"));
        verifierStructure(pdf);
    }

    @Test
    void exporteUneFactureHistoriqueSansQuantiteNiArticle() {
        var facture = new Facture(43, "HIST-43", "BC-2", null, null, null, new BigDecimal("1000.00"),
                LocalDate.of(2026, 12, 9), StatutPaiement.HISTORIQUE, BigDecimal.ZERO, BigDecimal.ZERO,
                null, BigDecimal.ZERO, null, BigDecimal.ZERO);
        String pdf = new String(FacturePdf.generer(facture), Charset.forName("windows-1252"));

        assertTrue(pdf.contains("Article : —"));
        assertTrue(pdf.contains("Quantité facturée : —"));
        assertTrue(pdf.contains("Paiement : Facture historique"));
        assertTrue(pdf.contains("Quantité autorisée : —"));
        verifierStructure(pdf);
    }

    @Test
    void conserveUnLongMotifSurPlusieursPages() {
        var facture = new Facture(44, "FAC-44", "BC-3", "Papier", 10, BigDecimal.ONE, BigDecimal.TEN,
                LocalDate.of(2026, 12, 10), StatutPaiement.BLOQUE, BigDecimal.ZERO, BigDecimal.ZERO,
                "é".repeat(7000) + "FIN-MOTIF", BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.ZERO);
        String pdf = new String(FacturePdf.generer(facture), Charset.forName("windows-1252"));

        assertTrue(pdf.contains("/Count 3"));
        assertTrue(pdf.contains("FIN-MOTIF"));
        verifierStructure(pdf);
    }

    private static void verifierStructure(String pdf) {
        assertTrue(pdf.startsWith("%PDF-1.4"));
        assertTrue(pdf.endsWith("%%EOF\n"));
        var flux = Pattern.compile("/Length (\\d+) >>\\nstream\\n([\\s\\S]*?)endstream").matcher(pdf);
        assertTrue(flux.find());
        do {
            assertEquals(Integer.parseInt(flux.group(1)), flux.group(2).getBytes(Charset.forName("windows-1252")).length);
        } while (flux.find());
        int xref = Integer.parseInt(pdf.substring(pdf.indexOf("startxref\n") + 10).strip().split("\n")[0]);
        assertTrue(pdf.substring(xref).startsWith("xref\n"));
        String[] entrees = pdf.substring(xref).split("\n");
        int taille = Integer.parseInt(entrees[1].split(" ")[1]);
        for (int i = 1; i < taille; i++) {
            int position = Integer.parseInt(entrees[i + 2].substring(0, 10));
            assertTrue(pdf.substring(position).startsWith(i + " 0 obj\n"));
        }
    }
}
