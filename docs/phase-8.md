# Phase 8 · Sauvegarde et synchronisation différentielle

Heracles `2.0.0-beta.3` expose le service `world.snapshots()` sur le thread propriétaire. Il sauvegarde l’état de simulation. La vue `world.snapshot(uuid)` de la file de commandes garde son rôle de lecture concurrente.

## Sauvegarder et restaurer

```java
var binary = new BinaryStatisticCodec();
byte[] data = binary.encode(source.snapshots().capture());
var report = target.snapshots().restore(binary.decode(data), owners::get);
```

Le moteur enregistre les UUID, les profils demandés, les identifiants publics des statistiques et leurs valeurs de base. Une statistique dérivée a un marqueur de présence. Sa valeur est recalculée par le monde de destination. Les ressources et les statistiques temporelles sauvegardent leur quantité ou leur valeur courante. L’horloge du monde de destination continue à avancer indépendamment. Les effets sont restaurés dans leur ordre d’application, avec la durée restante ajoutée à l’horloge de destination. Le jeu fournit les objets propriétaires au moteur pour que les groupes et les règles de profils restent accessibles.

Une statistique personnalisée exige un `StatisticCodec<T>` enregistré par identifiant avant `freeze()`. Les deux mondes doivent enregistrer le même identifiant de codec et interpréter ses octets de la même façon. Un codec doit prendre en charge les valeurs nulles si la statistique les autorise. Le service copie les valeurs selon les règles de la statistique. Les anciennes statistiques sans représentation explicite font échouer la capture.

L’import applique les règles suivantes.

- Chaque entité est préparée dans un conteneur temporaire. Elle est publiée après la validation de ses dépendances et la réconciliation de ses capacités. La portée d’atomicité est l’entité. Les entités valides importées auparavant restent publiées après une erreur ultérieure.
- Le mode strict s’arrête à la première erreur. Le mode tolérant signale les entrées incompatibles, les valeurs rejetées et les effets inapplicables. Un problème structurel, comme un profil inconnu ou une dépendance absente après filtrage, entraîne le rejet de l’entité entière et figure dans le rapport.
- Un UUID déjà chargé doit être associé à la même instance de propriétaire. Le handle est conservé. Les effets et leurs planifications sont reconstruits. Les anciennes références de modificateur doivent être renouvelées après restauration.
- Les limites de destination s’appliquent aux ressources restaurées. Le modèle garde uniquement l’état courant. Une migration entre définitions différentes relève du jeu.
- Une enveloppe binaire malformée est rejetée intégralement, quel que soit le mode d’import.

## Format binaire HERC v1

Tous les champs numériques sont big-endian. Les longueurs et compteurs utilisent quatre octets non signés, avec des plafonds inférieurs à la limite du type Java `int`. Une chaîne consiste en une longueur en octets suivie de UTF-8 standard, avec rejet des séquences invalides.

| Élément | Encodage |
| --- | --- |
| En-tête | ASCII `HERC`, version u16 à 1, flags u16 à 0, nombre d’entités u32 |
| Entité | Deux i64 pour l’UUID, nombre de profils u32, chaînes des profils, nombre de statistiques u32, statistiques, nombre d’effets u32, effets |
| Statistique | Identifiant UTF-8, tag u8, longueur u32, charge utile |
| Effet | Longueur u32, version u8 à 1, chaînes clé/source/groupe, opération u8, cumul u8, priorité i32, limite i32, marqueur entier u8, magnitude i64 ou f64, présence d’échéance u8, durée restante i64 si présente |

Les tags des statistiques sont 1 pour un double, 2 pour un entier long, 3 pour un booléen, 4 pour une ressource, 5 pour une statistique temporelle, 6 pour une statistique dérivée, 7 pour une valeur personnalisée, 8 pour un compteur. Les ressources et les statistiques temporelles utilisent un f64, les compteurs un i64. Le booléen vaut 0 ou 1. La charge dérivée fait zéro octet. La charge personnalisée contient la chaîne d’identification du codec suivie de ses octets.

Les opérations 0 à 6 sont `ADD`, `SUBTRACT`, `ADD_PERCENT`, `MULTIPLY`, `OVERRIDE`, `CLAMP_MIN`, `CLAMP_MAX`. Les politiques 0 à 6 sont `STACK`, `UNIQUE`, `REPLACE`, `REFRESH_DURATION`, `KEEP_HIGHEST`, `KEEP_LOWEST`, `LIMITED_STACK`. Le marqueur entier vaut 1 pour i64 et 0 pour f64. Le marqueur d’échéance vaut 1 si une durée est présente et 0 pour un effet permanent.

Les chaînes sont limitées à 4 096 octets, les charges et les entrées d’effets à 1 Mio, le message à 64 Mio. Le codec accepte jusqu’à 100 000 entités, 4 096 profils et 65 536 statistiques ou effets par entité. Les profils et valeurs sont encodés par identifiant trié. L’ordre des entités et des effets suit les listes du modèle.

## Deltas et acquittement

```java
ReplicationCursor acknowledged = null;
var initial = source.snapshots().delta(uuid, acknowledged);
acknowledged = target.snapshots().apply(owner, acknowledged, initial);

// Après des écritures côté source
var next = source.snapshots().delta(uuid, acknowledged);
acknowledged = target.snapshots().apply(owner, acknowledged, next);
```

Chaque lecteur conserve son propre curseur, composé de l’UUID, d’une génération et d’une révision. La première demande renvoie une image complète. Une génération différente envoie une nouvelle image. Un propriétaire détaché renvoie un ordre de retrait lorsque le lecteur a déjà un curseur. L’ordre de livraison et la conservation des curseurs relèvent de l’appelant. En cas de perte du curseur, repartir d’une image complète.

Le suivi est activé à la première demande. Le moteur marque le conteneur lors des mutations et compare les valeurs au prochain export. Une table bornée à la taille du registre conserve la dernière révision par clé et permet de restituer les suppressions pour un lecteur en retard tant que la génération reste valide. Plusieurs mutations peuvent être regroupées en une seule différence d’état. Les profils et la liste des effets sont envoyés avec le delta. Le cache de calcul reste indépendant. Le modèle de delta est transportable par l’intégrateur. Le codec HERC v1 encode les images complètes.

Les mesures isolent l’encodage, le décodage et la restauration de 1 ou 100 entités, ainsi que l’export avec 0, 1 ou 16 clés modifiées. La même opération JMH inclut ici les écritures nécessaires pour rendre le delta disponible. [Données JMH](benchmarks/phase-8/snapshot.json)

| Opération | Charge | Temps moyen ± marge JMH | Allocation par opération |
| --- | ---: | ---: | ---: |
| Encodage | 100 entités | 1,43 ± 0,26 ms | 1 024 665 o |
| Décodage | 100 entités | 1,19 ± 0,29 ms | 980 991 o |
| Restauration | 100 entités | 0,59 ± 0,19 ms | 206 310 o |
| Export du delta | 0 clé modifiée | 0,90 ± 0,34 µs | 792 o |
| Écriture et export du delta | 1 clé modifiée | 7,25 ± 2,29 µs | 4 824 o |
| Écritures et export du delta | 16 clés modifiées | 10,78 ± 5,59 µs | 5 183 o |

Les moyennes et marges proviennent de deux JVM et cinq itérations de mesure par JVM pour chaque scénario. Les allocations sont celles du moteur en mémoire. La taille d’un paquet dépend du transport choisi pour les deltas.
