package com.itu.achat_vente_stock;

import java.math.BigDecimal;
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
}
