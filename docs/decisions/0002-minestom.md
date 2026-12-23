# 0002 — Minestom plutôt que Paper

**Statut :** Acceptée (2026-12-22)

## Contexte
Avec un moteur souverain ([0001](0001-moteur-souverain.md)), tout le code vanilla de Paper (IA, physique, entités) est à neutraliser. Minestom part de zéro : aucun comportement par défaut, des instances légères par partie, de meilleures performances. Il est utilisé en production par Hollow Cube, EmortalMC, BlueDragonMC et Phantazm.

## Décision
Le serveur de jeu est une application **Minestom** autonome en Kotlin. Le jeu *est* le serveur, ce n'est pas un plugin.

## Conséquences
- Pas de BetterModel, WorldEdit, MockBukkit ni run-paper. Remplaçants : WSEE ([0006](0006-rendu-unitrenderer-wsee.md)), arène générée par code ([0009](0009-arene-generee-source-unique.md)) et `net.minestom:testing` ([0007](0007-tests-minestom-in-process.md)).
- Une seule version du protocole est supportée (la plus récente) : pas de vieux clients, et il faut suivre les mises à jour de Minecraft.
- Le corpus est plus confidentiel que celui de Bukkit : les agents doivent lire le code source et la Javadoc de Minestom plutôt que deviner. Épingler la version.
- Le moteur étant indépendant, revenir à Paper ne demanderait de réécrire que `:apps:server`.

## Alternatives écartées
- **Paper + BetterModel** : écosystème plus riche, mais le vanilla est à contourner partout.
