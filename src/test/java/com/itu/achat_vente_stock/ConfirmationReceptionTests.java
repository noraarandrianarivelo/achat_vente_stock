package com.itu.achat_vente_stock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.itu.achat_vente_stock.entities.Departement;
import com.itu.achat_vente_stock.entities.Role;
import com.itu.achat_vente_stock.entities.Utilisateur;
import com.itu.achat_vente_stock.repository.CommandeRepository;
import com.itu.achat_vente_stock.repository.CommandeRepository.Commande;
import com.itu.achat_vente_stock.repository.CommandeRepository.BonCommande;
import com.itu.achat_vente_stock.repository.ProduitRepository;
import com.itu.achat_vente_stock.repository.StockRepository;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;
import com.itu.achat_vente_stock.service.PropositionService;
import com.itu.achat_vente_stock.service.SuiviAchatService;

class ConfirmationReceptionTests {

    private CommandeRepository commandes;
    private ProduitRepository produits;
    private UtilisateurRepository utilisateurs;
    private StockRepository stock;
    private SuiviAchatService service;

    @BeforeEach
    void setUp() {
        commandes = mock(CommandeRepository.class);
        produits = mock(ProduitRepository.class);
        utilisateurs = mock(UtilisateurRepository.class);
        stock = mock(StockRepository.class);
        service = new SuiviAchatService(commandes, produits, utilisateurs, stock);

        var role = new Role(6, SuiviAchatService.ROLE_MAGASINIER);
        var departement = new Departement(5, "Logistique");
        var magasinier = new Utilisateur(4, "Julie", "julie@test.com", "test", departement, role);
        when(utilisateurs.findById(4)).thenReturn(Optional.of(magasinier));
        when(produits.existsById(10)).thenReturn(true);
        var roleFinance = new Role(7, PropositionService.ROLE_FINANCE);
        var directrice = new Utilisateur(5, "Nadia", "nadia@test.com", "test", departement, roleFinance);
        when(utilisateurs.findById(5)).thenReturn(Optional.of(directrice));
    }

    @Test
    void receptionPartielleAjouteSeulementLaQuantiteAccepteeAuStock() {
        var commande = new Commande(1, "BC-1", "Fournisseur A", 10, "Souris", "piece",
                new BigDecimal("10"), BigDecimal.ZERO, false);
        when(commandes.verrouillerCommande(1)).thenReturn(commande);
        when(commandes.commande(1)).thenReturn(commande);
        when(commandes.receptionDejaSaisie(org.mockito.ArgumentMatchers.any())).thenReturn(false);

        service.enregistrerReception(4, 1, 10, null, new BigDecimal("5"), new BigDecimal("5"),
                BigDecimal.ZERO, "Réception partielle", UUID.randomUUID());

        verify(stock).crediter(10, new BigDecimal("5"));
        verify(commandes, never()).creerFactureAutomatique(any(), anyInt(), anyInt(), any(), any(), any());
        verify(commandes).enregistrerReception(eq(1), eq(10), eq(null), eq(4),
                eq(new BigDecimal("5")), eq(new BigDecimal("5")), eq(BigDecimal.ZERO),
                eq(BigDecimal.ZERO), eq("Réception partielle"), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void surplusAccepteEstIdentifieSansReliquat() {
        var commande = new Commande(1, "BC-1", "Fournisseur A", 10, "Souris", "piece",
                new BigDecimal("10"), BigDecimal.ZERO, false);
        when(commandes.verrouillerCommande(1)).thenReturn(commande);
        when(commandes.commande(1)).thenReturn(commande);
        when(commandes.receptionDejaSaisie(org.mockito.ArgumentMatchers.any())).thenReturn(false);

        service.enregistrerReception(4, 1, 10, null, new BigDecimal("20"), new BigDecimal("15"),
                BigDecimal.ZERO, "Surplus exceptionnel accepté", UUID.randomUUID());

        verify(stock).crediter(10, new BigDecimal("15"));
        verify(commandes, never()).creerFactureAutomatique(any(), anyInt(), anyInt(), any(), any(), any());
        verify(commandes).enregistrerReception(eq(1), eq(10), eq(null), eq(4),
                eq(new BigDecimal("20")), eq(new BigDecimal("15")), eq(BigDecimal.ZERO),
                eq(new BigDecimal("5")), eq("Surplus exceptionnel accepté"), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void quantiteMiseEnQuarantaineNeVaPasAuStockUtilisable() {
        var commande = new Commande(1, "BC-1", "Fournisseur A", 10, "Sucre blanc", "tonne",
                new BigDecimal("4"), BigDecimal.ZERO, false);
        when(commandes.verrouillerCommande(1)).thenReturn(commande);
        when(commandes.commande(1)).thenReturn(commande);
        when(commandes.receptionDejaSaisie(org.mockito.ArgumentMatchers.any())).thenReturn(false);

        service.enregistrerReception(4, 1, 10, null, new BigDecimal("4"), BigDecimal.ZERO,
                new BigDecimal("4"), "Produit différent conservé temporairement", UUID.randomUUID());

        verify(stock).mettreEnQuarantaine(10, new BigDecimal("4"));
        verify(commandes, never()).creerFactureAutomatique(any(), anyInt(), anyInt(), any(), any(), any());
    }

    @Test
    void produitDifferentRefuseSansObservationEstRejete() {
        var commande = new Commande(1, "BC-1", "Fournisseur A", 10, "Souris", "piece",
                new BigDecimal("10"), BigDecimal.ZERO, false);
        when(commandes.verrouillerCommande(1)).thenReturn(commande);
        when(produits.existsById(11)).thenReturn(true);

        assertThrows(IllegalArgumentException.class,
                () -> service.enregistrerReception(4, 1, 11, "Clés USB", new BigDecimal("10"),
                        BigDecimal.ZERO, BigDecimal.ZERO, "", UUID.randomUUID()));
    }

    @Test
    void receptionAvecQuantiteRefuseeGenereUnBonDeRetour() {
        var commande = new Commande(1, "BC-1", "Fournisseur A", 10, "Souris", "piece",
                new BigDecimal("10"), BigDecimal.ZERO, false);
        when(commandes.verrouillerCommande(1)).thenReturn(commande);
        when(commandes.commande(1)).thenReturn(commande);
        when(commandes.receptionDejaSaisie(org.mockito.ArgumentMatchers.any())).thenReturn(false);
        when(commandes.receptionPourJeton(org.mockito.ArgumentMatchers.any())).thenReturn(Optional.of(99));

        service.enregistrerReception(4, 1, 10, null, new BigDecimal("10"), new BigDecimal("8"),
                BigDecimal.ZERO, "2 souris défectueuses", UUID.randomUUID());

        verify(stock).crediter(10, new BigDecimal("8"));
        verify(commandes).creerBonRetourDepuisReception(eq(99), eq(4));
        verify(commandes, never()).creerFactureAutomatique(any(), anyInt(), anyInt(), any(), any(), any());
    }

    @Test
    void receptionConformeCreeUneFactureAvecPdfEtDetailsDeCommande() {
        var commande = new Commande(1, "BC-1", "Fournisseur A", 10, "Souris", "piece",
                new BigDecimal("10"), BigDecimal.ZERO, false);
        var bon = new BonCommande(1, "BC-1", LocalDateTime.of(2026, 12, 9, 10, 0),
                "Fournisseur A", "Souris", "piece", new BigDecimal("10"), new BigDecimal("12000.00"),
                new BigDecimal("120000.00"), 7, "RECEPTION_COMPLETE");
        when(commandes.verrouillerCommande(1)).thenReturn(commande);
        when(commandes.commande(1)).thenReturn(commande);
        when(commandes.receptionConformePourFacturation(1)).thenReturn(true);
        when(commandes.bonCommande(1)).thenReturn(bon);
        when(commandes.creerFactureAutomatique(eq(bon), eq(10), eq(4), eq("FAC-1"), any(), any()))
                .thenReturn(42);

        var resultat = service.enregistrerReception(4, 1, 10, null, new BigDecimal("10"), null,
                BigDecimal.ZERO, "", UUID.randomUUID());

        assertEquals(Optional.of(42), resultat);
        var pdf = org.mockito.ArgumentCaptor.forClass(byte[].class);
        verify(commandes).creerFactureAutomatique(eq(bon), eq(10), eq(4), eq("FAC-1"), any(), pdf.capture());
        org.junit.jupiter.api.Assertions.assertTrue(new String(pdf.getValue(), java.nio.charset.StandardCharsets.ISO_8859_1)
                .startsWith("%PDF-1.4"));
    }

    @Test
    void receptionConformeAvecFactureExistanteNeCreePasDeDoublon() {
        var commande = new Commande(1, "BC-1", "Fournisseur A", 10, "Souris", "piece",
                new BigDecimal("10"), BigDecimal.ZERO, false);
        when(commandes.verrouillerCommande(1)).thenReturn(commande);
        when(commandes.commande(1)).thenReturn(commande);
        when(commandes.receptionConformePourFacturation(1)).thenReturn(true);
        var facture = new CommandeRepository.Facture(7, "EXISTANTE", "BC-1", "Souris", 10,
                new BigDecimal("10"), new BigDecimal("120000.00"), LocalDate.now(),
                CommandeRepository.StatutPaiement.HISTORIQUE, BigDecimal.ZERO, BigDecimal.ZERO,
                null, BigDecimal.ZERO, new BigDecimal("12000.00"), BigDecimal.ZERO);
        when(commandes.facturesPourRapprochement(1)).thenReturn(List.of(facture));

        assertEquals(Optional.empty(), service.enregistrerReception(4, 1, 10, null,
                new BigDecimal("10"), null, BigDecimal.ZERO, "", UUID.randomUUID()));
        verify(commandes, never()).creerFactureAutomatique(any(), anyInt(), anyInt(), any(), any(), any());
    }

    @Test
    void renvoiDuFormulaireRetourneLePdfSansRepeterLaReception() {
        var commande = new Commande(1, "BC-1", "Fournisseur A", 10, "Souris", "piece",
                new BigDecimal("10"), new BigDecimal("10"), true);
        when(commandes.verrouillerCommande(1)).thenReturn(commande);
        when(commandes.receptionDejaSaisie(any())).thenReturn(true);
        when(commandes.factureAutomatiquePourCommande(1)).thenReturn(Optional.of(42));

        assertEquals(Optional.of(42), service.enregistrerReception(4, 1, 10, null,
                new BigDecimal("10"), null, BigDecimal.ZERO, "", UUID.randomUUID()));
        org.mockito.Mockito.verifyNoInteractions(stock);
        verify(commandes, never()).creerFactureAutomatique(any(), anyInt(), anyInt(), any(), any(), any());
    }

    @Test
    void pdfAccessibleAuMagasinierEtALaFinanceMaisPasAuxAutresRoles() {
        byte[] pdf = "%PDF-test".getBytes();
        when(commandes.facturePdf(42)).thenReturn(pdf);
        assertArrayEquals(pdf, service.facturePdf(4, 42));
        assertArrayEquals(pdf, service.facturePdf(5, 42));
        var employe = new Utilisateur(6, "Jean", "jean@test.com", "test", new Departement(1, "IT"),
                new Role(1, "EMPLOYE"));
        when(utilisateurs.findById(6)).thenReturn(Optional.of(employe));
        assertThrows(SecurityException.class, () -> service.facturePdf(6, 42));
    }

    @Test
    void factureAvecPrixDifferentEstBloquee() {
        var commande = new Commande(1, "BC-1", "Fournisseur A", 10, "Souris", "piece",
                new BigDecimal("10"), new BigDecimal("10"), true);
        when(commandes.verrouillerCommande(1)).thenReturn(commande);
        var appelsFactures = new java.util.concurrent.atomic.AtomicInteger();
        var facture = new com.itu.achat_vente_stock.repository.CommandeRepository.Facture(
                1, "FAC-1", "BC-1", "Souris", 10,
                new BigDecimal("10.000"), new BigDecimal("300000.00"),
                LocalDate.of(2026, 12, 9),
                com.itu.achat_vente_stock.repository.CommandeRepository.StatutPaiement.EN_ATTENTE,
                BigDecimal.ZERO, BigDecimal.ZERO, null, BigDecimal.ZERO,
                new BigDecimal("12000.00"), BigDecimal.ZERO);
        when(commandes.facturesPourRapprochement(1)).thenAnswer(invocation ->
                appelsFactures.incrementAndGet() == 1 ? List.of() : List.of(facture));
        when(commandes.enregistrerFacture(eq(1), eq(10), eq(null), eq(5), eq("FAC-1"),
                eq(LocalDate.of(2026, 12, 9)), eq(new BigDecimal("10.000")),
                eq(new BigDecimal("300000.00")))).thenReturn(true);

        service.enregistrerFacture(5, 1, 10, null, "FAC-1",
                LocalDate.of(2026, 12, 9), new BigDecimal("10.000"),
                new BigDecimal("300000.00"));

        verify(commandes).enregistrerRapprochement(eq(1),
                eq(com.itu.achat_vente_stock.repository.CommandeRepository.StatutPaiement.BLOQUE),
                eq(BigDecimal.ZERO), eq(BigDecimal.ZERO),
                org.mockito.ArgumentMatchers.contains("diffère du prix convenu"));
    }
}
