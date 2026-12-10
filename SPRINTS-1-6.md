# Fonctionnement des sprints 1 à 6

Ce document décrit le circuit d’achat et de réception tel qu’il existe dans l’application, ainsi que les cas métier prévus et leur niveau de prise en charge. Les limites indiquées sont importantes : une donnée affichée ou enregistrée n’implique pas nécessairement qu’un processus de retour, de remplacement ou de réclamation soit entièrement automatisé.

## Acteurs de test

Les scripts de données créent normalement les comptes suivants, avec le mot de passe `test` :

| Étape | Utilisateur | Identifiant | Rôle |
| --- | --- | --- | --- |
| Demande | Jean | `jean@test.com` | Employé IT |
| Approbation du besoin | Paul | `paul@test.com` | Chef de département IT |
| Comparaison et choix d’offre | Marc | `marc@test.com` | Acheteur |
| Décision financière | Nadia | `nadia@test.com` | Directrice financière |
| Approbation finale et BC | Sarah | `sarah@test.com` | Directrice générale |
| Réception et retours | Julie | `julie@test.com` | Magasinier |

Le besoin créé par Jean doit être approuvé par le chef de son département, Paul. Le magasinier Julie est l’actrice du module réception. Nadia saisit et consulte les factures.

## Sprint 1 — Demande et approbation du besoin

1. L’employé ouvre `/besoins/nouveau`, choisit un produit actif, saisit une quantité, une date souhaitée et un motif.
2. Le besoin est rattaché à l’employé et à son département, puis reçoit le statut `ENVOYE`.
3. Le chef du même département consulte `/besoins/en-attente`, ouvre le besoin et l’approuve ou le refuse.
4. Un refus exige un motif. Un chef ne peut traiter que les besoins de son propre département.
5. Un besoin approuvé passe à `APPROUVE`; un refus passe à `REFUSE`.

Les utilisateurs hors département Achats ne peuvent pas créer une demande portant sur une matière première. Cette règle est appliquée au niveau du service.

## Sprint 2 — Comparaison, proposition et bon de commande

1. Marc consulte les besoins approuvés à `/achats/besoins`. La quantité à acheter tient compte du stock disponible et des distributions déjà enregistrées.
2. Si un besoin est entièrement couvert par le stock, l’acheteur peut le distribuer. Sinon, il compare les offres disponibles pour la quantité manquante.
3. La comparaison affiche les prix unitaires et totaux, les délais de livraison et de paiement et leurs écarts par rapport à la meilleure offre. Le nombre minimum de fournisseurs et les seuils sont configurables dans les paramètres de comparaison.
4. Marc choisit une offre. Une proposition `A_VALIDER` est créée et le besoin passe à `EN_ACHAT`.
5. La proposition est consultable par la direction financière et la direction générale. Nadia peut enregistrer une décision financière avec un motif. Sarah peut approuver ou refuser la proposition.
6. L’approbation de Sarah crée le bon de commande, numéroté `BC-<id proposition>`. Un refus DG renvoie le besoin au service Achats.

**À noter :** le code permet d’enregistrer la décision financière, mais la validation DG n’exige pas actuellement qu’une décision financière préalable ait été enregistrée ou acceptée. La validation DG reste celle qui crée le bon de commande.

## Sprint 3 — Établissement de l’état de réception

Julie consulte les commandes à réceptionner sur `/suivi-achats/receptions` et peut ouvrir `/suivi-achats/receptions/etat`. Pour saisir une réception, elle choisit le bon de commande, le produit reçu, les quantités et une observation si une anomalie est constatée.

Pour chaque réception, le système conserve les quantités reçues, acceptées et refusées. L’état affiché est déterminé ainsi :

- **Conforme** : produit attendu, aucune quantité refusée ou en quarantaine, quantités acceptées couvrant la quantité reçue et commande entièrement satisfaite.
- **Livraison partielle conforme** : réception conforme mais le cumul accepté reste inférieur à la quantité commandée.
- **Non conforme** : produit différent, quantité refusée ou quantité en quarantaine.

Une observation est requise lorsqu’il y a un refus ou une mise en quarantaine. Le contrôle arithmétique garantit que les quantités reçues sont réparties entre accepté, refusé et quarantaine.

## Sprint 4 — Confirmation de la réception

La soumission du formulaire enregistre le bon de réception. Les quantités acceptées du produit commandé sont ajoutées au stock utilisable. Les quantités mises en quarantaine sont ajoutées séparément au stock de quarantaine et ne sont pas distribuables comme stock utilisable.

Le reliquat est calculé à partir de la quantité commandée moins le cumul des quantités acceptées. Une commande partiellement reçue reste dans la liste des commandes à réceptionner ; une réception complète la retire de cette liste. Le formulaire de réception permet aussi de saisir un surplus accepté et l’historique identifie la quantité acceptée au-delà du reste commandé.

La migration Sprint 4 ajoute les champs de quarantaine et de surplus aux réceptions et crée `stocks_quarantaine`. Elle doit être exécutée une seule fois après les migrations de base.

## Sprint 5 — Bons de retour

Lorsqu’une réception contient une quantité refusée supérieure à zéro, l’application génère automatiquement un bon de retour rattaché à cette réception. Le numéro suit le format `BRT-<id réception>`. Le bon reprend le fournisseur, le bon de commande, la réception, le produit reçu, la quantité refusée, l’observation et le magasinier. Il commence avec le statut `A_VALIDER`.

Marc (rôle `ACHETEUR`) consulte les bons à `/suivi-achats/retours` et approuve ou refuse chaque bon en attente. Un refus exige un motif et la décision est historisée avec l’utilisateur et la date. Après approbation, Julie (rôle `MAGASINIER`) confirme sur cette même page que le retour a effectivement été remis au fournisseur ; le bon passe alors à `RESOLU`, avec l’utilisateur et la date de confirmation enregistrés. Un nouveau bon ne peut être créé que si aucun bon n’existe pour cette réception ou si le dernier bon a été refusé. Les versions refusées restent dans l’historique.

Les statuts suivent donc le cycle `A_VALIDER` → `APPROUVE` ou `REFUSE` ; un retour approuvé passe à `RESOLU` après confirmation physique. Les quantités en quarantaine ne sont pas comptées comme refusées et ne produisent pas automatiquement un bon de retour.

## Sprint 6 — Création et contrôle des factures

Nadia accède à `/suivi-achats/factures/nouveau`, sélectionne un bon de commande, puis saisit le produit facturé, le numéro et la date de facture, la quantité et le montant. Plusieurs factures peuvent être associées au même bon de commande avec des numéros distincts.

Le rapprochement vérifie :

- que le produit facturé correspond au produit commandé ;
- que le prix unitaire calculé à partir du montant et de la quantité facturés correspond au prix unitaire convenu ;
- que la quantité facturée ne dépasse pas les quantités acceptées et disponibles pour rapprochement ;
- qu’une facture ne peut pas être autorisée pour un produit dont aucune quantité conforme n’a été acceptée.

Les statuts visibles sont `EN_ATTENTE`, `AUTORISE`, `PARTIEL` et `BLOQUE` (les anciennes factures peuvent apparaître `HISTORIQUE`). L’écran affiche la quantité et le montant autorisés, le reste à livrer, le prix facturé, le prix convenu et les quantités refusées.

Une facture supérieure à la quantité acceptée à ce jour peut être autorisée partiellement si la commande a encore un reliquat. Si le reliquat est épuisé et que la facture dépasse la quantité acceptée, elle est bloquée. Les factures en attente ou partielles sont recalculées lors des nouvelles réceptions.

Le contrôle des prix est strict : le prix unitaire facturé doit être égal au prix convenu. Il n’y a pas de seuil de tolérance ni de procédure d’approbation manuelle d’un écart dans ce sprint.

## Cas métier du cahier des charges

| Cas | Comportement actuel |
| --- | --- |
| 1. Commandé 10, reçu 5 | Pris en charge : accepter 5. Le stock utilisable augmente de 5 et il reste 5 à livrer. Une nouvelle réception peut compléter la commande. |
| 2. Commandé 10, reçu 20 | Pris en charge : par défaut, le système accepte au plus le reliquat (10) et refuse le surplus (10), ce qui génère un bon de retour. Le magasinier peut aussi saisir une quantité acceptée explicite. |
| 3. Commandé 10, reçu 5, facture de 10 | Pris en charge partiellement : la facture peut être enregistrée, et jusqu’à 5 unités/leur montant proratisé sont autorisés si le prix et le produit correspondent et qu’il reste à livrer. Le reste attend la réception suivante. |
| 4. Souris commandées, clés USB reçues | Pris en charge pour l’enregistrement du produit différent et le refus par défaut ; la quantité refusée entraîne un bon de retour. **Limite :** le service ne force pas explicitement la quantité acceptée à zéro si l’utilisateur saisit une valeur manuellement, et un produit différent accepté n’est pas ajouté au stock utilisable. Pour le flux normal, laisser la quantité acceptée à zéro et documenter le refus. |
| 5. Reçu 10, accepter 8, refuser 2 | Pris en charge : 8 sont ajoutés au stock utilisable, 2 sont refusés et un bon de retour est généré. Une observation est nécessaire. |
| 6. Panne constatée après utilisation et paiement | Non pris en charge : il n’existe pas encore de fonctionnalité de réclamation après réception, de popup ni d’envoi d’e-mail au fournisseur. |
| 7. Commandé 10, reçu 20, accepter 15, refuser 5 | Partiellement pris en charge : le surplus accepté de 5 est enregistré, les 15 acceptés entrent au stock utilisable et les 5 refusés génèrent un bon de retour. **Limite facture :** le rapprochement plafonne la quantité disponible à la quantité commandée ; une facture de 15 sera donc bloquée si la commande était de 10, malgré le surplus accepté. |
| 8. Sucre blanc commandé, sucre roux reçu et conservé en attendant un remplacement | Non pris en charge dans cette forme : la quarantaine est disponible pour le produit commandé uniquement. Le système refuse de placer en quarantaine un produit différent de celui de la commande. Il n’existe pas de suivi de promesse ou de remplacement fournisseur. |

## Points encore hors périmètre ou à compléter

- Réclamation après utilisation et envoi de courriel au fournisseur.
- Déblocage ou transfert d’une quantité de quarantaine vers le stock utilisable après régularisation.
- Suivi d’un remplacement fournisseur et traçabilité du produit remplacé.
- Retour séparé par ligne : chaque bon reprend la quantité refusée totale de la réception correspondante.
- Acceptation et facturation du surplus au-delà de la quantité initialement commandée.
- Tolérance configurable sur les écarts de prix et validation manuelle d’une facture bloquée.
- Contrôle de prix sur le total de plusieurs factures, frais annexes, taxes et avoirs ; le contrôle actuel compare le prix unitaire calculé.
- Règlement effectif des factures : le statut « autorisé » indique un montant rapproché, pas la preuve d’un paiement bancaire.

## Préparation de la base

Pour une nouvelle base, l’ordre prévu par les dépendances SQL est :

1. `sql/init_commercial.sql`
2. `sql/init-Noah.sql`
3. `sql/init-fournisseurs.sql`
4. `sql/init-suivi-achats.sql`
5. `sql/init-confirmation-reception.sql`
6. `sql/init-bon-retour.sql`
7. `sql/proposition_achat_data.sql` (données de démonstration facultatives)

Les scripts `init-suivi-achats.sql` et `init-confirmation-reception.sql` modifient le schéma existant. Ne les rejouez pas sur une base déjà migrée sans vérifier leur contenu et l’état du schéma.

**Attention :** dans la version actuelle de `sql/init-Noah.sql`, Nadia est insérée deux fois et la dernière instruction `VALUES` se termine par une virgule superflue. Corrigez ou retirez ce bloc redondant avant d’exécuter le script ; le premier bloc des utilisateurs contient déjà Nadia.

Pour tester automatiquement le projet :

```bash
./mvnw test
```
