# 0001 — Le moteur est souverain, Minecraft ne fait qu'afficher

**Statut :** Acceptée (2026-12-22)

## Contexte
On veut pouvoir jouer une partie entière sans client, avec un résultat identique au jeu réel (tests, replays, équilibrage, IA adverse). Si Minecraft déplace les unités (pathfinding ou physique vanilla), le simulateur ne peut que l'approximer.

## Décision
Le moteur calcule toutes les positions, tous les états, coups et morts. Le serveur consomme un `TickOutput` en écriture seule. Seules des **commandes** de joueur remontent vers le moteur.

## Conséquences
- Il n'existe qu'une seule vérité : headless et serveur sont identiques au tick près, et les replays deviennent possibles.
- Collisions, terrain et déplacements sont à coder soi-même. On commence avec une arène plate pour en limiter le coût.
- Les unités ne sont pas des mobs : rien ne peut les pousser ni les faire glisser.

## Alternatives écartées
- **Hybride** (le moteur décide, Minecraft déplace) : démarrage plus rapide, mais headless approximatif et replays impossibles.
- **IA vanilla des mobs** : comportement imprévisible et impossible à tester.
