package com.itu.achat_vente_stock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.itu.achat_vente_stock.entities.Departement;
import com.itu.achat_vente_stock.entities.Role;
import com.itu.achat_vente_stock.entities.Utilisateur;
import com.itu.achat_vente_stock.repository.CommandeRepository;
import com.itu.achat_vente_stock.repository.CommandeRepository.Commande;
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
        var roleAcheteur = new Role(8, "ACHETEUR");
        var acheteur = new Utilisateur(6, "Marc", "marc@test.com", "test",
                new Departement(4, "Achats"), roleAcheteur);
        when(utilisateurs.findById(6)).thenReturn(Optional.of(acheteur));
    }

    @Test
    void exportPdfReserveALaFinanceEtRefuseLesFacturesInexistantes() {
        var facture = new CommandeRepository.Facture(42, "FAC-42", "BC-1", "Papier", 10,
                new BigDecimal("8"), new BigDecimal("96000.00"), LocalDate.of(2026, 12, 10),
                CommandeRepository.StatutPaiement.AUTORISE, new BigDecimal("8"), new BigDecimal("96000.00"),
                null, new BigDecimal("2"), new BigDecimal("12000.00"), BigDecimal.ZERO);
        when(commandes.facture(42)).thenReturn(facture);

        assertThrows(SecurityException.class, () -> service.facturePdf(4, 42));
        assertThrows(SecurityException.class, () -> service.facturePdf(6, 42));
        org.mockito.Mockito.verify(commandes, org.mockito.Mockito.never()).facture(42);
        byte[] pdf = service.facturePdf(5, 42);
        org.junit.jupiter.api.Assertions.assertTrue(new String(pdf, java.nio.charset.StandardCharsets.ISO_8859_1)
                .startsWith("%PDF-1.4"));
        verify(commandes).facture(42);
        when(commandes.facture(999)).thenThrow(new java.util.NoSuchElementException("Facture introuvable."));
        assertThrows(java.util.NoSuchElementException.class, () -> service.facturePdf(5, 999));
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
    }

        @Test
        void magasinierPeutGenererUnBonQuandAucunNExiste() {
                when(commandes.creerBonRetourDepuisReception(99, 4)).thenReturn(Optional.of("BRT-99"));

                org.junit.jupiter.api.Assertions.assertEquals("BRT-99", service.genererBonRetour(4, 99));
        }

        @Test
        void magasinierPeutRegenererApresRefusDuPrecedent() {
                when(commandes.creerBonRetourDepuisReception(99, 4)).thenReturn(Optional.of("BRT-99-42"));

                org.junit.jupiter.api.Assertions.assertEquals("BRT-99-42", service.genererBonRetour(4, 99));
        }

        @Test
        void magasinierNePeutPasRegenererUnBonNonRefuse() {
                when(commandes.creerBonRetourDepuisReception(99, 4)).thenReturn(Optional.empty());

                assertThrows(IllegalStateException.class, () -> service.genererBonRetour(4, 99));
        }

        @Test
        void acheteurPeutApprouverUnBonDeRetourEnAttente() {
                when(commandes.deciderBonRetour(99, 6, "APPROUVE", "")).thenReturn(true);

                service.deciderBonRetour(6, 99, "APPROUVE", "");

                verify(commandes).deciderBonRetour(99, 6, "APPROUVE", "");
        }

        @Test
        void refusDuBonDeRetourExigeUnMotif() {
                assertThrows(IllegalArgumentException.class,
                                () -> service.deciderBonRetour(6, 99, "REFUSE", "  "));
        }

        @Test
        void magasinierNePeutPasApprouverUnBonDeRetour() {
                assertThrows(SecurityException.class,
                                () -> service.deciderBonRetour(4, 99, "APPROUVE", ""));
        }

        @Test
        void magasinierConfirmeUnRetourApprouve() {
                when(commandes.confirmerRetourEffectue(99, 4)).thenReturn(true);

                service.confirmerRetourEffectue(4, 99);

                verify(commandes).confirmerRetourEffectue(99, 4);
        }

        @Test
        void retourNePeutEtreConfirmeAvantApprobationAcheteur() {
                when(commandes.confirmerRetourEffectue(99, 4)).thenReturn(false);

                assertThrows(IllegalStateException.class, () -> service.confirmerRetourEffectue(4, 99));
        }

        @Test
        void acheteurNePeutPasConfirmerLeRetourPhysique() {
                assertThrows(SecurityException.class, () -> service.confirmerRetourEffectue(6, 99));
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
