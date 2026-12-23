# 0009 — Arène générée par code depuis une source unique

**Statut :** Acceptée (2026-12-22)

## Contexte
La grille de nav du moteur et les blocs affichés doivent correspondre exactement. WorldEdit n'existe pas sur Minestom.

## Décision
L'arène est décrite par un `ArenaDef` YAML. Le moteur en tire sa grille de nav ; le serveur en génère les blocs dans l'instance. Il n'existe aucune autre source.

## Conséquences
- Pas de divergence possible entre ce qui est affiché et ce qui est simulé.
- Au jalon 1, l'arène est plate. À partir de J3, le relief et les obstacles passent dans le YAML ; une finition manuelle éventuelle se fera via un format de monde (Anvil ou Polar) dont la grille sera vérifiée contre le YAML.
