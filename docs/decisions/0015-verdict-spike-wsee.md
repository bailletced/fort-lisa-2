# 0015 — Verdict du spike WSEE : WSEE 13.0.4 derrière `WseeRenderer`

**Statut :** Proposée (2026-12-23, stream G). L'humain l'accepte.

## Contexte
L'[ADR 0006](0006-rendu-unitrenderer-wsee.md) met le rendu derrière `UnitRenderer` et demande un spike sur WorldSeedEntityEngine (WSEE) : compatibilité avec la version épinglée (Minestom `2026.12.17a-26.4.1`, Minecraft 26.4.1, [ADR 0014](0014-versions-retenues.md)), coût par tick pour 200 modèles à 8 os, qualité de l'API. Le spike vit dans `apps/server/src/**/render/wsee/**` : `WseeRenderer`, `WseeModelPack`, et un pilote de test (`SpikeRenderDriver`, l'ordre de C4) en attendant le `RenderDriver` du stream F.

**WSEE aujourd'hui :** dépôt `AtlasEngineCa/WorldSeedEntityEngine` (Apache-2.0, ~225 étoiles, dernier commit 2026-08-28, release 13.0.0 le 2026-08-03). Publié **hors de Maven Central**, sur un Reposilite tenu par l'auteur : `https://reposilite.atlasengine.ca/public`, coordonnées `net.worldseed.multipart:WorldSeedEntityEngine`. Dernière version 13.0.4, compilée en Java 25 contre Minestom `2026.07.22-26.2` déclaré `compileOnly` : c'est notre Minestom qui est utilisé à l'exécution. Dépendances d'exécution : commons-io, zt-zip, javax.json (glassfish) ; Gson vient de Minestom.

**Fonctionnement :** `PackBuilder.generate` lit les `.bbmodel` d'un dossier (le JSON de Blockbench, format générique accepté, structure `groups` du format 5 comprise) et écrit le pack de ressources (un modèle d'item par os, sélectionné par `custom_model_data` sur `magma_cream` via un `range_dispatch` dans `assets/minecraft/items/`) et les fichiers `model.geo.json`/`model.animation.json` lus à l'exécution. `ModelEngine.loadMappings` charge ces données. Un modèle est une sous-classe de `GenericModelImpl` : une entité `item_display` par os, passagère d'un armor stand racine ; `AnimationHandlerImpl` planifie une tâche par modèle (début de tick) qui interpole les clips et n'envoie que les transformations qui changent.

## Mesures (méthode et résultats)
`WseeRendererPerfTest` (`:apps:server:integrationTest`, `net.minestom:testing`) : 200 modèles de 8 os (`spike_soldier.bbmodel`, ressource de test), en grille, qui avancent tous à chaque tick ; chaque unité alterne marche (clip en boucle) et attaque (clip `slash` de 0,75 s, départs décalés : un clip démarre à chaque tick) ; un `Damaged` (clip `hit`) sur une unité sur dix par tick ; un joueur de test voit tout. Un tick mesuré = les appels C4 (`spawn`/`onEvent`/`update`/`despawn`) + `env.tick()` (tâches d'animation WSEE, tick des entités, envoi des paquets). 200 ticks de chauffe, 1 000 mesurés, `System.nanoTime`. Conteneur `dev` (8 cœurs, JDK 25, tas de test 512 Mo par défaut), machine partagée avec d'autres builds.

| Mesure (six exécutions, machine calme) | Valeur |
|---|---|
| Durée du tick, moyenne / médiane | 1,8 à 3,6 ms / 1,6 à 2,8 ms |
| p95 / p99 / max | 2,7 à 7,9 ms / 4,5 à 18,4 ms / 6,6 à 48 ms |
| dont appels du renderer (moyenne) | 0,20 à 0,44 ms |
| GC sur les 1 000 ticks | 62 à 169 ms |
| Entités | 1 800 (8 os + 1 racine par modèle) |
| Paquets par tick et par joueur | 1 230 (1 030 métadonnées de transformation, 200 positions) |
| Octets par tick et par joueur, non compressés | ~39 Ko, soit ~0,8 Mo/s |
| Encodage de ces paquets (hors de la mesure du tick) | ~1,9 à 3,1 ms par tick |

Le budget de l'[ADR 0013](0013-cible-100v100.md) (p99 < 50 ms) est tenu avec une large marge ; le moteur et le serveur gardent l'essentiel du tick. Sous forte charge de la machine (d'autres builds à 300 % CPU), le p99 est monté à 45–63 ms : c'est la contention, pas WSEE, mais `ServerPerfTest` (stream F) y sera aussi sensible. Limites : `TestConnection` garde les paquets en objets (ni encodage ni réseau dans la mesure du tick, encodage estimé à part) ; un seul joueur (le coût des paquets croît avec le nombre de joueurs) ; aucun client réel n'a affiché le pack.

## Compatibilité avec la version épinglée
- **Une rupture à l'exécution, contournée localement.** Depuis Minestom 2026.12, `EquipmentHandler.getEquipmentsPacket()` renvoie `null` pour une entité sans équipement ; `BoneEntity.updateNewViewer` (WSEE) l'envoie sans test au nouveau spectateur, et la connexion lève une `NullPointerException` : aucun modèle ne peut être montré à un joueur. `BlockbenchModel.generateRoot()` fournit une racine (`EmptyEquipmentRootBone`) qui renvoie un emplacement vide, ce que Minestom 26.2 envoyait. Le test `a walking unit sends bone transforms to its viewers every tick` le couvre. À signaler en amont.
- **Sources de WSEE recompilées contre Minestom 26.4.1** (sonde du spike, hors dépôt) : seule `EmotePlayer` (paquet `gestures`) ne compile plus (`swingMainHand(boolean)` a disparu) : `NoSuchMethodError` si on l'appelle. Nous ne l'utilisons pas. `Pos.fromPoint`, utilisé par les os `hitbox` et `vfx`, est marqué pour suppression.
- Le reste du chemin utilisé (chargement, pack, `init`, animations en boucle et uniques, spectateurs, `destroy`) passe les 5 tests d'intégration.
- L'option JVM `--add-opens java.base/java.lang=ALL-UNNAMED` du README n'est plus nécessaire (aucune réflexion dans 13.0.4 ; le README a aussi une version de retard).

## Qualité de l'API
- **Bien :** charge le `.bbmodel` tel quel (pas d'export Bedrock) ; `playRepeat`/`playOnce` avec fondu, `AnimationCompleteEvent` ; n'envoie que les os qui bougent ; Apache-2.0 ; code lisible et testé.
- **Moins bien :** état statique global (`ModelEngine.loadMappings`, les correspondances d'un seul pack par JVM, écouteurs ajoutés au gestionnaire global à chaque appel) ; une tâche planifiée par modèle, cadencée par le scheduler de Minestom et non par nos `TickOutput` ; un seul canal de clip unique : `hit` interrompt `slash` (pas de calque), et un clip unique terminé rend la main au clip en boucle (d'où l'arrêt de la boucle sur `death`) ; spectateurs gérés à la main (`addViewer`) ; noms d'os réservés (`hitbox`, `vfx`, `seat` contenus dans le nom, `head`, `nametag`) ; pas de `pack.mcmeta` généré ; dépôt Maven auto-hébergé (disponibilité, une seule organisation).

## Décision
**Verdict positif, sous conditions :** `WseeRenderer` s'appuie sur WSEE 13.0.4.
- Version figée (`apps/server/wsee.gradle.kts`), dépôt limité au groupe `net.worldseed.multipart` (`settings.gradle.kts`, `exclusiveContent`), somme de contrôle dans `gradle/verification-metadata.xml`.
- Le serveur n'utilise de WSEE que `PackBuilder`, `ModelEngine.loadMappings`, `GenericModelImpl` (via `BlockbenchModel`) et `AnimationHandlerImpl`, tous confinés à `render/wsee/**`. Jamais `EmotePlayer` ni les os `hitbox`/`vfx`.
- Toute montée de Minestom relance `:apps:server:integrationTest` ; le contournement `EmptyEquipmentRootBone` disparaît quand WSEE teste ce `null`.
- `PlaceholderRenderer` reste le renderer de référence pour la parité et `ServerPerfTest` (ADR 0013).

## Conséquences
- Stream H : les modèles `.bbmodel` passent par `WseeModelPack` sans conversion ; éviter les noms d'os réservés ci-dessus.
- Stream F : le serveur appelle `WseeModelPack.load` une fois au démarrage, puis `WseeRenderer.addViewer` à l'arrivée d'un joueur ; la source `integrationTest` du spike s'efface devant la sienne (voir `wsee.gradle.kts`), avec la propriété `minestom.inside-test`.
- J2 (pack de ressources) : servir le pack, écrire `pack.mcmeta` pour 26.4.1, vérifier l'affichage et l'orientation (`mcYaw`) en client réel ; mesurer le débit réel avec compression (~0,8 Mo/s par joueur non compressé à 200 unités).
- Si WSEE ne suit plus Minestom, le **plan B** reste celui de l'ADR 0006, chiffré par ce spike : (1) convertir le `.bbmodel` (os, cubes, UV, textures) en un modèle d'item par os et un `range_dispatch` ; (2) une entité `item_display` par os, passagère d'une racine ; (3) échantillonner les clips (keyframes linéaires et Catmull-Rom) et n'envoyer que les transformations qui changent, avec l'interpolation du client (2 ticks) ; (4) clips pilotés par `animation`/`animationStartTick` de `UnitView`, avec un calque pour `hit`. Environ 1 500 lignes, l'essentiel dans la conversion du pack.

## Alternatives écartées
- **Renderer maison tout de suite :** WSEE fonctionne et tient le budget ; le plan B reste prêt.
- **bbstom (EmortalMC), hephaestus-engine :** non évalués en profondeur ; WSEE est le seul des trois à suivre Minecraft 26.x, et hephaestus n'a ni rotations libres ni animations mathématiques.
- **WSEE par JitPack ou en source vendue :** JitPack construit depuis Git sans garantie de reproductibilité ; vendre les sources ferait de nous les mainteneurs.
