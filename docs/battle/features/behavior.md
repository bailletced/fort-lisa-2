# Comportement

> Contexte : battle · Statut : implémentée · Jalon : après J1 (ADR 0024)

## But

Chaque type d'unité a son tempérament, réglé en YAML : un pillard attaque ce qu'il voit et marche sur la base ennemie, un
villageois évite l'ennemi et gagne son refuge, un ermite ne riposte que s'il est frappé. Sans cela, toutes les unités chargent l'ennemi
le plus proche, où qu'il soit.

## Règles

- Une unité a une liste ordonnée ; à chaque décision, le premier comportement valide gagne, et `HOLD` si aucun ne l'est
  (`BehaviorChoice`, engine.md §5.1).
- Une condition désigne l'ennemi concerné : le mieux noté des ennemis perçus, et accessibles pour `ENGAGE` (`TargetChoice`), l'agresseur, ou la bannière ennemie où qu'elle soit (`BANNER`, §5.2).
- Un ennemi est remarqué à `radius` et abandonné au-delà de `leash` (`PerceptionDef`). L'écart évite l'hésitation au seuil ;
  il ne vaut que pour la cible du comportement évalué (§5.2).
- Une unité qui a une `alarm` alerte, quand elle attaque (sauf un héros) ou est frappée, ses alliés jusqu'à cette distance : ils perçoivent alors toute l'arène, pour de bon (`raiseAlarm`, §5.2).
- `ENGAGE` seul choisit une capacité et attaque. `AVOID` s'éloigne en ligne droite, même acculé.
- `ADVANCE` cesse à `ADVANCE_ARRIVED` du lieu, une fois sur le même appui que lui, et ne reprend qu'au-delà d'`ADVANCE_AGAIN` : une unité arrivée puis bousculée,
  ou qui s'éloigne pour combattre, n'hésite pas (`BehaviorChoice`, §5.1).
- `lead` mène à un lieu ceux qui suivent l'unité : elle s'arrête si aucun héros n'est près d'elle, ou devant un ennemi ; sans joueur, elle va seule. La trace le montre comme `advance` (`BehaviorChoice`, `isFollowed`, §5.1, [demeure](dwelling.md)).
- `obey` suit l'ordre donné à l'armée d'un siège, avec ses propres distances d'arrivée ; sans ordre, ou une fois arrivée, la liste continue (`BehaviorChoice`, §5.1, §11, [siège](siege.md)).
- L'agresseur est le premier à avoir frappé (`Damage`, §7), oublié s'il meurt ou sort de `leash` (`BehaviorChoice`, §5.2).
- La peur force `FLEE`, puis l'unité revient à son dernier choix (`DecisionSystem`, §5.4 étape 1).
- Sans `perception` ni `behaviors`, une unité perçoit toute l'arène et engage : les unités du J1 n'ont pas changé.
- Un lieu inconnu de l'arène, ou où l'unité ne tient pas, est refusé au chargement (`BehaviorsLeadToAPlaceRule`).
- Sans chemin vers l'ennemi ou le lieu, `ENGAGE` et `ADVANCE` ne sont pas valides ([traversée](traversal.md)).
- Non traité : une foule trop large pour arriver, dont le bord pousse sans fin ; plusieurs `advance`, `lead` ou `obey` dans une liste (`UnitsAdvanceToOnePlaceRule`) ; revenir
  à son poste après un combat, car `HOLD` reste là où l'unité se trouve (un `advance` la ramène).

## Contrat observable

- Trace : `behavior` (`engage`, `avoid`, `advance`, `hold`, `flee`) et `targetId`, l'ennemi attaqué ou évité.
- `StateChanged` seulement entre `IDLE` et `MOVING` : passer d'`ADVANCE` à `ENGAGE` en marchant n'émet rien.
- Avec `debug`, `topCandidates` ne contient que les ennemis perçus, et reste vide si aucune entrée `enemy_perceived` ou `lead` n'a
  été évaluée.
- Clés YAML : `perception.radius`, `perception.leash`, `perception.alarm`, `behaviors` d'une unité ; `places` d'une arène.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Choix | `BehaviorChoice`, `TargetChoice` |
| Système | `DecisionSystem` |
| Définitions | `BehaviorDef`, `EnemyCondition`, `PerceptionDef`, `Place` |
| Règles | `BehaviorsLeadToAPlaceRule`, `UnitsAdvanceToOnePlaceRule` |
| Lecture | `BehaviorYaml`, `ArenaYaml` |

## Tests de référence

- `TemperamentTest` (Unit/Domain) : hostile, pacifique, neutre, ordre de la liste (`a peaceful unit never attacks, even
  cornered`, `a neutral unit strikes back at its attacker, not at its nearest enemy`).
- `AlarmTest` (Unit/Domain) : l'alerte, et qui ne veut que la bannière.
- `BehaviorYamlTest` (Integration/Infra) : clés, bornes et erreurs.
- Golden `temperaments` (Acceptance) : les trois tempéraments dans une bataille.

## Décisions

- `AVOID` est distinct de `FLEE` : la peur est subie et prend fin, l'évitement est choisi. Un seul nom ne dirait pas à
  l'unité, quand sa peur cesse, si elle doit continuer à fuir.
- L'ennemi évité occupe `targetId`, comme une cible : la laisse s'applique de la même façon, sans second champ.
- Avec une perception bornée, des obstacles pour elle dans l'arène ou des unités volantes dans la bataille, une unité en `HOLD` ne cherche qu'à sa cadence : une recherche par tick coûterait trop à
  1 000 unités.
