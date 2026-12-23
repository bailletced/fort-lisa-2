# 0016 — Clean architecture et DDD, un module Gradle par couche

**Statut :** Acceptée (2026-12-22). Remplace le découpage technique initial (`engine`, `content`, `trace`, `cli`, `server`).

## Contexte
Le projet sera écrit par des agents en parallèle. Les frontières doivent être imposées par la machine, pas seulement décrites. La méthode est reprise d'un projet existant de l'équipe (monolithe modulaire DDD, frontières vérifiées par analyse statique, stratégie de test par niveau), puis adaptée à Kotlin et à une simulation temps réel.

## Décision
- Les modules sont organisés par **bounded context** et par **couche** : `:battle:domain` (le moteur), `:battle:application` (cas d'usage et ports), `:battle:infra-content`, `:battle:infra-trace` (adaptateurs), et `:apps:cli`, `:apps:server` (points d'entrée).
- Le **graphe Gradle** impose le sens des dépendances dès la compilation. Konsist vérifie le placement dans les packages et le nommage ; detekt, les API interdites.
- Les briques DDD sont adaptées à une simulation ([architecture.md](../architecture.md)) : agrégat `Match`, règles `…Rule`, value classes, événements de domaine ; pas de repository, pas de bus.
- Dans la boucle de tick, la performance l'emporte sur la pureté du modèle.

## Conséquences
- Plus de modules au J0, mais des frontières vérifiées sans effort ensuite.
- Le CLI et le serveur partagent `MatchSession` : la parité entre headless et serveur découle de la structure.
- Un second contexte (`lobby`, J5) suivra le même gabarit, avec des événements d'intégration.

## Alternatives écartées
- **Modules techniques** (`engine`, `content`…) : frontières de couche implicites, et logique d'orchestration dupliquée entre CLI et serveur.
- **Un seul module avec des packages** : frontières vérifiées seulement par Konsist, pas par le compilateur.
