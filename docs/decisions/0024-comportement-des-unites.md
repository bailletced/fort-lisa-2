# 0024 — Comportement des unités : cycle d'action explicite et liste de priorités en YAML

**Statut :** Acceptée (2026-12-24).

## Contexte
Les unités devront avancer vers un lieu, tenir une position, fuir, subir des effets (peur, brûlure…) et, avec le relief (J3), emprunter des échelles et des étages. Leur comportement doit se régler en YAML, rester lisible, et tenir avec **1 000 unités simultanées** au total. Trois limites de l'existant :

- **`UnitStateKind` mélange deux questions.** `WINDUP`, `RECOVER` ou `CHARGING` disent où en est l'action ; `APPROACH` et `FLEEING` disent ce que l'unité veut. Chaque nouvelle intention ou chaque nouvel effet demanderait un état et ses transitions vers tous les autres. `APPROACH` exige en outre une cible vivante : une unité ne peut pas marcher vers un lieu.
- **Les transitions sont dispersées** entre `DecisionSystem`, `AbilitySystem`, `DeathSystem` et les kinds. `World.enterState` accepte n'importe laquelle, et la table d'[engine.md §5.5](../engine.md#55-transitions) n'est pas vérifiée par le code.
- **La perception couvre toute l'arène** ([engine.md §5.2](../engine.md#52-choix-de-cible)). Une unité a donc toujours un ennemi à poursuivre, alors qu'un *lane pusher* demande d'avancer et de combattre ce qui approche.

## Décision

### 1. L'état ne décrit que l'action en cours
- États : `IDLE`, `MOVING`, `WINDUP`, `CHARGING`, `RECOVER`, `KNOCKED_BACK`, `DEAD`. `MOVING` remplace `APPROACH` et `FLEEING` : l'unité se déplace, son comportement dit pourquoi.
- Une **fonction pure**, dans un seul fichier du domaine, donne l'état suivant pour un état et un déclencheur nommé (`START_ATTACK`, `STRIKE`, `KNOCK_BACK`, `INTERRUPT`, `DIE`…). Elle se lit comme la table du §5.5.
- Les systèmes déclenchent (`world.fire(unit, START_ATTACK)`) et ne nomment plus l'état d'arrivée. Une transition illégale est une erreur, jamais ignorée.

### 2. Le comportement est une liste de priorités
- Chaque unité a une liste ordonnée de comportements en YAML. **Le premier dont la condition est vraie gagne** ; `hold` est toujours valide, `advance` tant que l'unité n'est pas arrivée.
- Comme pour les capacités ([ADR 0005](0005-donnees-yaml.md)), comportements et conditions sont des ensembles **fermés**, codés en Kotlin et paramétrés en YAML. Premiers comportements : `engage`, `avoid` (s'éloigner d'un ennemi sans attaquer, pour les unités pacifiques), `advance` (vers un lieu nommé de l'arène), `hold`.
- L'ordre de décision est fixe : **comportement, puis cible, puis capacité**. La cible garde son score en blocs (§5.2) et la capacité son utilité (§5.3). Une condition désigne l'ennemi concerné ; seul `engage` choisit une capacité et peut attaquer.
- Un comportement peut être **forcé** par un effet, comme la fuite par la peur (`flee`, absent du YAML) : il passe avant la liste, et l'unité revient ensuite à son dernier choix.

Forme indicative ; [data-formats.md](../data-formats.md) fixera les clés :

```yaml
perception: { radius: 12.0, leash: 16.0 }
behaviors:
  - { do: engage, when: enemy_perceived }
  - { do: advance, to: enemy_base }
```

### 3. La perception est bornée
- `radius` est la distance à laquelle une unité remarque un ennemi, `leash` (≥ `radius`) celle à laquelle elle l'abandonne. L'écart entre les deux évite l'hésitation au seuil ; toute condition à seuil suit ce principe.
- La recherche passe par `SpatialQuery` jusqu'à 8 blocs. Au-delà, lire toutes les unités coûte moins cher : avec un `radius` de 12, l'index ralentit d'un tiers une bataille de 1 000 unités (1,3 ms par tick contre 1,0). Une condition s'évalue une fois par décision, jamais une fois par candidat.
- Sans ces clés, une unité perçoit toute l'arène et n'a que `engage` : c'est le comportement actuel.

### 4. Ce que les ADR suivants devront respecter
- **Effets (peur, brûlure…) :** ils se superposent au cycle d'action et n'ajoutent pas d'état. Ils se composent en YAML à partir d'effets codés.
- **Navigation (J3) :** le comportement choisit **où** aller, la navigation **par où**. Une échelle est un lien du graphe, réservé à certaines classes de traversée. Une case pourra porter plusieurs surfaces superposées : la hauteur du sol se lit donc à un seul endroit, plus dans `arena.floorY`, et le YAML désigne un lieu par son nom.

### 5. Pas de bibliothèque
La machine tient en un fichier. Une bibliothèque tiendrait son propre état à côté de `UnitState`, seule source du hash et des replays.

## Mise en œuvre
Chaque étape est une PR ; celles qui touchent un contrat suivent la règle `contract: …`.

1. **Fonction de transition** sur les états actuels, `FLEEING` compris. Goldens inchangés.
2. **`MOVING` et le champ `behavior`**, la fuite devenant un comportement forcé. Le hash, la trace et le visualiseur changent : les goldens sont régénérés, mais positions, coups, morts et vainqueurs doivent rester identiques.
3. **Liste de comportements en YAML, perception bornée, `advance` et `hold`**, avec un scénario dédié.

À chaque étape, `make stress` doit tenir 1 000 unités dans le budget serveur de l'[ADR 0013](0013-cible-100v100.md), dont les seuils ne changent pas.

## Conséquences
- La fonction de transition se teste cas par cas, sans `World`, et un test peut la comparer à la table d'engine.md.
- Une unité au comportement nouveau s'écrit en YAML ; seul un nouveau comportement ou une nouvelle condition demande du code.
- La trace doit porter le comportement choisi, sinon une liste mal ordonnée ne se diagnostique pas dans le visualiseur.
- Une liste de priorités ne nuance pas : elle ne sait pas dire « plutôt fuir, sauf si l'ennemi est presque mort » sans une condition dédiée.
- `make stress` ne mesure pas la fluidité du client, qui reçoit environ 20 000 `item_display` pour 1 000 unités ([ADR 0015](0015-verdict-spike-wsee.md)). C'est la limite probable de l'objectif, à vérifier en jeu.

## Alternatives écartées
- **Utility AI généralisée** (somme pondérée de courbes) : plus nuancée, mais on ne lit pas dans le YAML ce que fera l'unité, et assez de petits scores compensent un cas à exclure. Elle reste possible plus tard, à l'intérieur d'un comportement.
- **Un état par effet ou intention** (l'approche de `FLEEING`) : simple pour un cas, mais une unité qui brûle, fuit et grimpe à la fois demanderait un état par combinaison.
- **Behavior tree en YAML :** plus expressif, mais verbeux ; la liste de priorités en garde l'essentiel. À reconsidérer pour un boss scripté.
- **États et transitions en YAML :** les données pourraient casser des invariants du moteur, comme les dégâts à `windupTicks`.
- **Scripts ou GOAP :** difficiles à valider au chargement et coûteux à 1 000 unités.
- **KStateMachine, stateless4j ou une autre bibliothèque :** voir la décision 5.
