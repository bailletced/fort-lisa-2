# 0033 — Rythme des vérifications : selon la maturité du travail

**Statut :** Acceptée (2026-12-28). Complète l'[ADR 0017](0017-methode-de-travail.md), dont elle change deux points : `check` n'est plus demandé à chaque petit pas, et la revue complète ne l'est plus pour un prototype.

## Contexte
Le prototype de la première demeure a pris plusieurs heures. Près de 60 % du temps actif est allé aux tests et à l'analyse statique, souvent relancés en entier pour une petite modification, et les retours du premier essai ont ensuite remplacé une bonne partie du code déjà relu.

## Décision
- **Les vérifications grandissent avec le travail :** la classe touchée à chaque modification, les modules touchés à chaque commit, `check` et une revue légère quand un prototype est prêt, tout le reste avant une PR. Le détail est dans `CLAUDE.md`, section « Verification pace ».
- **Les scripts font respecter ce rythme aux agents** ([tooling.md](../tooling.md#rythme-des-vérifications)) : outils lourds refusés avant `make stage-pr`, suite déjà verte sur les mêmes fichiers sautée, un seul build à la fois par worktree.

## Conséquences
- Un défaut que seuls `pitest`, Qodana ou la revue complète voient se découvre plus tard, au moment de la PR. La CI y passe toujours tout.
- Les seuils ne changent pas : 90 % en mutation, 17 sur chaque point de la revue complète.

## Alternatives écartées
- **Un hook de Claude Code sur le texte des commandes :** il laisse passer un script et refuse la simple lecture d'un rapport.
- **Des consignes seules :** l'habitude de tout relancer revient.
