# 0006 — Rendu derrière `UnitRenderer`, spike WSEE

**Statut :** Acceptée (2026-12-22)

## Contexte
BetterModel n'existe pas pour Minestom. Il existe des équivalents : WorldSeedEntityEngine (WSEE, le plus complet), bbstom (EmortalMC, minimaliste) et hephaestus-engine. Leur maturité et leur compatibilité avec les versions 26.x restent à vérifier.

## Décision
Le serveur parle uniquement à l'interface `UnitRenderer` (`fortlisa.apps.server.render`), en écriture seule, via `RenderDriver`. Il y aura deux implémentations : `PlaceholderRenderer` (des `block_display`, disponible tout de suite) et `WseeRenderer`, issu d'un **spike** au jalon 1. Si WSEE déçoit (version, performances, API), on écrit un renderer maison (`.bbmodel` → os en `item_display` + génération du pack de ressources), sans toucher au moteur.

## Conséquences
- Le moteur et les tests ne dépendent d'aucune bibliothèque de rendu.
- Le verdict du spike fera l'objet d'un nouvel ADR.

## Alternatives écartées
- **Renderer maison dès le départ** : gros chantier avant de voir quoi que ce soit.
