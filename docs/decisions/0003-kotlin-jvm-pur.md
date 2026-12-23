# 0003 — Moteur en Kotlin/JVM pur

**Statut :** Acceptée (2026-12-22)

## Contexte
Kotlin Multiplatform permettrait de faire tourner le moteur dans le navigateur, et donc dans le visualiseur. Mais le déterminisme entre JVM et JS (`sin`, `sqrt`, arrondis) n'est pas garanti, et le build devient plus complexe.

## Décision
Le domaine `:battle:domain` est un module Kotlin/JVM, qui ne dépend que de la stdlib. Le visualiseur lit des **traces** produites par le moteur ; il ne simule rien.

## Conséquences
- Une seule plateforme à rendre déterministe, et `StrictMath` est disponible.
- Le visualiseur reste un pur lecteur, découplé du moteur par le format de trace.
- Pour voir une variante, il faut relancer `cli run` (quelques millisecondes).

## Alternatives écartées
- **Kotlin Multiplatform (JVM + JS)**.
