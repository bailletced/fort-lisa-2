# 0026 — Une seule entité pour chaque unité éloignée

**Statut :** Acceptée (2026-12-25).

**En bref :** les 50 unités les plus proches d'un joueur gardent leur modèle complet, une entité par os. Les autres sont un seul `item_display` qui change d'image, comme un folioscope : chaque pose de chaque clip est un modèle d'item, fabriqué au démarrage. En 500 contre 500, le client passe d'environ 25 à plus de 70 images par seconde.

## Contexte
En 500 contre 500, le serveur tient son budget mais le client rame, surtout dès que les unités bougent. Une fois la racine des modèles changée ([ADR 0015](0015-verdict-spike-wsee.md) §Mise à jour), un client 26.4.1 profilé pendant la bataille passe 80 % de son fil de rendu à dessiner : environ la moitié pour les faces, l'autre pour le coût fixe de chaque entité affichée, quelle que soit sa taille. Réduire une unité à 6 ou 7 os ne suffisait pas : 25 images par seconde, 13 à 20 au départ des armées.

## Décision
- Un modèle d'unité peut avoir une version de loin, `<model>_far.bbmodel` : une partie des os du modèle complet, les mêmes clips aux mêmes durées, seulement les grands cubes. Elle est générée avec le modèle complet (`assets/models/generator/far.mjs`).
- `WseeModelPack` en tire une *page* tous les 2 ticks de chaque clip (`FlipBook`) : `PageBaker` place chaque cube de chaque os là où le client l'aurait dessiné, et écrit le tout comme un modèle d'item, `fortlisa:<model>_far/<clip>/<page>`. Les faces cachées dans un autre cube ou tournées vers le sol sont retirées.
- `WseeRenderer` (`DetailBudget`) montre le modèle complet des 50 unités les plus proches d'un joueur et la version de loin des autres (`PageModel`), choix refait tous les 10 ticks. Les changements de modèle sont étalés sur les 10 ticks suivants : un joueur qui saute d'une armée à l'autre en provoque une centaine, qui coûteraient plus de 50 ms en un seul tick. Une armée de 50 unités ou moins ne change donc pas.
- Un modèle sans version de loin (`dread_rider`) reste complet.
- **Chaque display d'un modèle WSEE a une largeur et une hauteur**, celui des jauges aussi : sans elles, le client le dessine même hors du champ de vision (`Display.noCulling`). Les renderers provisoires, sans modèle, ne sont pas concernés.

### Mesures
Client 26.4.1 réel lancé pour la mesure (1280 × 720, sans synchronisation verticale, Apple M1 Pro partagé avec d'autres builds), `stress-500v500`, vue de la position d'arrivée. Une seule exécution par ligne ; le profileur de la première était plus lourd, ce qui la pénalise un peu.

| Version | Immobile | Marche | Mêlée |
|---|---|---|---|
| 6 ou 7 os par unité éloignée, 100 détaillées | 20 à 35 | 13 à 26 | 21 à 40 |
| une entité par unité éloignée, 100 détaillées | 45 à 59 | 51 à 63 | 60 à 90 |
| la même, faces cachées retirées, 50 détaillées (retenue) | 80 à 93 | 68 à 86 | 73 à 113 |

## Conséquences
- Une unité éloignée s'anime par pas de 2 ticks, sans interpolation des membres ; sa position et son `yaw` glissent toujours.
- Un changement de modèle se voit peut-être de près : l'unité est recréée à sa position du serveur, que le client atteint d'ordinaire 3 ticks plus tard.
- Avec plusieurs joueurs, le choix est commun : les 50 unités comptent pour tous.
- Le pack de ressources gagne environ 280 modèles d'item ; il faut le recopier dans le client.
- `:apps:server` dépend de kotlinx-serialization-json, pour lire et écrire les modèles d'item.

## Alternatives écartées
- **Quelques os par unité éloignée :** essayé, mesuré ci-dessus ; le coût par entité reste.
- **Seuil de distance seul :** au cœur de la mêlée, des centaines d'unités sont proches ; seul un nombre borne ce que le client dessine.
- **Envoyer moins de mouvements** (pistes de l'ADR 0015) : allège le réseau, pas le dessin.
- **Demander un mod de rendu au joueur** : le jeu doit rester jouable avec un client vanilla.
