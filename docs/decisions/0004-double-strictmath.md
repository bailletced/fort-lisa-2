# 0004 — `Double` + `StrictMath` via une façade

**Statut :** Acceptée (2026-12-22)

## Contexte
Le déterminisme exige des calculs reproductibles. Depuis Java 17, les opérations de base sur les `double` sont strictes, mais `Math.sin`, `Math.sqrt`… peuvent utiliser des intrinsèques propres à chaque processeur.

## Décision
Tous les calculs du moteur utilisent `Double`. Les fonctions transcendantes passent par `fortlisa.battle.domain.math.EngineMath`, qui délègue à `StrictMath`. La liste des API interdites est tenue dans [engine.md §3.2](../engine.md#32-api-interdites-dans-battledomain-liste-canonique).

## Conséquences
- Le code reste lisible et naturel pour les agents.
- Déterministe sur toute JVM. Non portable tel quel vers JS, ce qui est assumé par [0003](0003-kotlin-jvm-pur.md).

## Alternatives écartées
- **Virgule fixe (Int/Long)** : garantie absolue et portable, mais verbeuse, sujette aux débordements et source fréquente d'erreurs.
