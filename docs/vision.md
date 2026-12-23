# Vision

## Le jeu

fort-lisa est un **auto-battler en équipe** de type *Castle Fight* (carte Warcraft III, 2008). C'est aussi un *lane pusher* : des vagues d'unités avancent vers la base ennemie.

- Deux équipes s'affrontent, avec jusqu'à 2 joueurs par équipe au départ (4 joueurs en tout). On peut aussi jouer contre une IA.
- Les joueurs **choisissent** leurs unités, mais ne les **contrôlent** pas : elles avancent et combattent seules.
- La stratégie tient dans la composition de l'armée et dans les **contres** (types de dégâts contre types d'armure, bonus contre certaines catégories d'unités).
- On gagne en perçant le château adverse.

Le joueur se connecte avec un **client Minecraft vanilla**, sans mod à installer. Le pack de ressources est envoyé par le serveur.

## Pourquoi commencer par un bac à sable façon TABS

Le premier jalon est un simulateur de bataille : on place deux armées, on lance la bataille, on regarde. Il isole les trois risques majeurs du projet :

1. **L'IA des unités** : des combats lisibles, crédibles et amusants.
2. **Les modèles animés** : la chaîne Blockbench → rendu dans Minestom.
3. **La tenue en charge** : combien d'unités à l'écran à 20 TPS.

Les voies, les châteaux, l'économie, les équipes et le lobby ne sont que des règles qui viendront par-dessus ce socle.

> La physique *ragdoll* de TABS n'est pas reproductible dans Minecraft. On compense avec des reculs exagérés, des projections, des morts variées, des particules et des sons.

## Ce qui fait l'originalité technique

Un **moteur de simulation souverain et déterministe**, indépendant de Minecraft. Une partie complète peut se jouer sans client ni serveur, en quelques millisecondes. Ce même code sert :

- au jeu réel, que Minestom affiche ;
- aux tests et aux replays de référence ;
- à l'équilibrage, par des milliers de batailles simulées ;
- plus tard, à l'IA adverse.

C'est la méthode classique des RTS (le *lockstep* d'Age of Empires, les replays de StarCraft II, la détection d'écarts de Factorio), appliquée à un serveur Minecraft. Elle fonctionne bien ici, car dans un auto-battler les joueurs ne donnent des ordres qu'au moment du placement.

## Ce qu'on ne fait pas (pour l'instant)

- Pas de contrôle direct des unités.
- Pas de physique vanilla : les unités ne sont pas des mobs Minecraft.
- Pas de noms sous licence. Les unités portent des noms génériques en attendant de définir un univers propre.
- Pas de compatibilité avec les anciens clients : Minestom ne parle qu'une seule version du protocole.

## Références à étudier

| Référence | Ce qu'elle apprend |
|---|---|
| Castle Fight (WC3) | Équilibrage en équipe, contres armure/attaque |
| Reign of Nether, édition Boobcat (mod, GPL-3.0) | A* + flow fields multithread pour des armées |
| Pixel Empires (plugin) | Ce que donne un RTS en plugin avec modèles animés, et ses limites |
| Hollow Cube, EmortalMC, Phantazm, BlueDragonMC | Serveurs Minestom en production |
| ImagineFun / COBALT | Minecraft utilisé comme simple écran pour des entités gérées ailleurs |
| Factorio (blog des développeurs) | Chasse au non-déterminisme |
