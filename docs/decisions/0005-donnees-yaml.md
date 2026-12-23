# 0005 — Unités et contenus en YAML validé

**Statut :** Acceptée (2026-12-22)

## Contexte
L'équilibrage doit pouvoir se faire sans recompiler, et le futur `cli balance` doit pouvoir faire varier les paramètres. Un agent doit pouvoir ajouter une unité sans toucher au moteur.

## Décision
Unités, capacités, arènes et scénarios sont décrits en YAML dans `data/`, chargés par l'adaptateur `:battle:infra-content` (kotlinx.serialization + kaml) en mode strict, derrière le port `ContentCatalog`, puis transformés en définitions Kotlin pures (`fortlisa.battle.domain.def`). Le comportement (*kind*) est en code ; son paramétrage (*ability*) est en données.

## Conséquences
- Toute clé inconnue ou référence cassée est une erreur de chargement, couverte par des tests.
- L'empreinte du contenu est stockée dans chaque replay : un changement d'équilibrage invalide les goldens, ce qui est voulu.

## Alternatives écartées
- **DSL Kotlin** : typé, mais il faut recompiler pour équilibrer, et le contenu se prête mal à la variation automatique.
