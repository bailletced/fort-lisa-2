# <Nom de la fonctionnalité, dans les termes de docs/ubiquitous-language.md>

> Contexte : battle · Statut : <à écrire | spécifiée | implémentée> · Jalon : J<n>

<!--
Modèle unique de page de fonctionnalité : docs/<contexte>/features/<fonctionnalite>.md, plus une ligne dans
docs/<contexte>/features/README.md. 80 lignes au plus. Le « comment » est dans le code et dans engine.md ; la page garde
ce que le code ne montre pas : le but, les règles voulues, le contrat observable, les décisions. Supprimer ce commentaire.
-->

## But

Deux ou trois phrases : ce que le joueur voit, et ce qu'il perd si ça ne marche pas.

## Règles

- Une règle par ligne, avec la classe qui l'applique et la section d'engine.md qui la spécifie : « Un piquier préfère une cible large (`DecisionSystem`, engine.md §5.2). »
- Les cas limites voulus, et ceux qu'on a choisi de ne pas traiter.

## Contrat observable

- Événements émis (`BattleEvent`) et leur ordre.
- Champs de trace et clés YAML concernés.
- Commandes joueur (à partir de J2).

## Points d'entrée

| Rôle | Classe |
|---|---|
| Système | `…System` |
| Kind | `…` |
| Règle | `…Rule` |
| Données | clé YAML `…` |

Dix lignes au plus. Des noms de classes, pas de chemins : `docCheck` vérifie que chaque identifiant entre backticks qui commence par une majuscule existe. Pas de constante ni de valeur d'enum dans ce tableau.

## Tests de référence

- Par niveau, ceux qui disent le mieux le comportement : `` `…` `` (Unit/Domain) pour les règles, un golden ou `CounterTest` (Acceptance) pour l'équilibre.

## Décisions

- Pourquoi c'est fait ainsi, et les options écartées. Rien à dire : supprimer la section.
