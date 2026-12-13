# Phase 0 — Référence Heracles 1.2.0

Le tag Git local `baseline/1.2.0` pointe sur le commit
`6ee95b485ac0e530afbdefde39503ee16c06f13c`, relevé sur le `main` du dépôt
Olympus-Engine et identique au `main` du fork. Le sous-projet JMH mesure ce code
de production avec l'infrastructure de la Phase 0.

## Comportements caractérisés

| Comportements vérifiés dans la suite courante | Observations de 1.2.0 à traiter en Phase 1 |
|---|---|
| Initialisation unique, y compris si deux threads la demandent simultanément, et erreur avant initialisation | Le registre manuel remplace silencieusement une définition qui porte le même ID. |
| Enregistrement manuel et découverte d'une classe annotée dotée d'un constructeur privé sans argument | Plusieurs instances du même ID peuvent coexister pour un UUID et la recherche renvoie la première. |
| Création d'instances personnalisées indépendantes, métadonnées et accès typé historique | Les collections internes restent exposées et modifiables. |
| Recherche absente, liste vide pour un UUID inconnu et suppression d'une statistique ou d'une entité | Les listes mutables ne protègent pas les modifications concurrentes pour un même UUID. |
| Accès concurrents avec un UUID indépendant par thread | Le scan peut publier des inscriptions partielles et reporte certaines erreurs de constructeur jusqu'à la création. |

Dans le commit de référence des tests et benchmarks (`6a7be97`), les deux
tests de doublons portent le tag JUnit `legacy-observation` et s'exécutent
avec `-PlegacyObservations`. Le test concurrent de la suite couvre des UUID
indépendants. Les [tests de Phase 1](phase-1.md) vérifient les opérations
concurrentes sur un même UUID.

Le workflow GitHub Actions exécute le build, la suite courante et un test
de lancement JMH sous Java 21 et Java 25. Ce test JMH vérifie l'exécution du
module sur les runners. La campagne de référence ci-dessous se rejoue sur
la machine de mesure.

## Protocole JMH

Le [rapport HTML autonome](benchmarks/index.html) permet de sélectionner la
phase, le test JMH et la configuration. Les mesures des phases 0 et 1 sont
intégrées. Pour consulter une autre phase, charger ses fichiers JSON
depuis le rapport. Conserver `index.html`, `report.css` et `report.js`
dans le même dossier.

Le jeu nominal couvre 1 000 entités avec 20 statistiques et un profil homogène.
Les lectures suivent un ordre séquentiel ou une permutation pseudo-aléatoire
déterministe. La consultation par UUID mesure le coût de récupération de
l'objet, puis de lecture de son champ. La lecture directe garde une référence
vers ce même objet. Les recherches absentes couvrent un ID de statistique
inconnu sur un UUID présent et une liste demandée pour un UUID inconnu.

Le scénario de cycle de vie mesure la création et la destruction complètes
d'un profil dans une même opération. Le scénario de mise à jour mesure un
lot complet. Il modifie une statistique par entité active et cible
respectivement 1 %, 10 % et 100 % des entités. La mesure du lot est en
`ns/op`, avec une opération par lot.

Les essais de montée en charge mesurent trois chemins de lecture aléatoire
avec deux profils disjoints alternés. Les tailles retenues sont 100 × 10,
10 000 × 20 et 100 000 × 64. Ces essais couvrent les bornes du jeu de données.
Le module permet de combiner librement les tailles, les profils et les ordres
de lecture via les paramètres JMH.

### Rejouer les mesures

Depuis la racine du dépôt, avec `JAVA_HOME` sur le JDK de référence et sur
une machine sans autre charge significative, exécuter sous PowerShell.

```powershell
.\gradlew.bat --no-daemon :benchmarks:installDist
powershell -NoProfile -File .\benchmarks\run-reference.ps1 -OutputDirectory .\build\benchmark-replay
```

Le dossier de sortie doit être nouveau. Les fichiers JSON bruts contiennent
les temps par itération ainsi que les mesures d'allocation et de collecte
du profileur JMH `gc`. Les valeurs sont exprimées en nanosecondes par
opération et en octets alloués par opération, selon la métrique. Pour limiter
la comparaison à un scénario, utiliser la tâche Gradle `:benchmarks:run`
avec un filtre et des paramètres JMH explicites. [OpenJDK JMH](https://github.com/openjdk/jmh)

Pour chaque phase qui touche un chemin mesuré, conserver la sortie dans un
nouveau dossier. Comparer les mêmes méthodes et paramètres, avec les mêmes
JDK, matériel, heap, GC et durées. Une référence vers un objet historique
sert de point de comparaison avec les accès directs des phases suivantes.
Pour une fonctionnalité nouvelle, conserver ses premières mesures comme
référence à partir de la phase où elle devient disponible.

## Campagne de référence

| Paramètre | Valeur |
|---|---|
| Date | 11 décembre 2026 |
| CPU | Intel Core i7-8565U, 4 cœurs et 8 threads |
| OS | Windows 11 Professionnel x64, build 26300 |
| RAM visible | 15,8 Gio |
| JVM | Amazon Corretto 21.0.8+9-LTS, HotSpot 64 bits |
| Heap et GC | `-Xms1g -Xmx1g -XX:+UseG1GC` |
| JMH | 1.37, un thread, profileur `gc`, mode temps moyen |
| Nominal | 2 forks, 3 itérations de chauffe et 3 itérations de mesure de 500 ms par fork |
| Montée en charge | 1 fork, 2 itérations de chauffe et 2 itérations de mesure de 250 ms |

| Scénario nominal | Temps moyen (ns/op) | Marge JMH à 99,9 % (ns/op) | Allocation (o/op) |
|---|---:|---:|---:|
| Lecture aléatoire par référence directe | 3,52 | 0,49 | < 0,01 |
| Recherche aléatoire d'une statistique par UUID | 538 | 560 | 208 |
| Recherche aléatoire de la liste par UUID | 4 530 | 596 | 0,06 |
| Création et destruction d'un profil | 700 | 108 | 968 |

La marge de la recherche d'une statistique par UUID dépasse la moyenne sur
cette campagne. Son allocation est beaucoup plus stable. Les mesures
élémentaires sont disponibles dans les résultats bruts. [Nominal](benchmarks/phase-0/nominal.json),
[100 entités](benchmarks/phase-0/scale-100.json),
[10 000 entités](benchmarks/phase-0/scale-10000.json),
[100 000 entités](benchmarks/phase-0/scale-100000.json)

Les essais de montée en charge utilisent un protocole court. Ils servent à
repérer les écarts de coût avec la taille. Pour quantifier un écart modeste,
augmenter les durées et le nombre de forks, puis rejouer les deux versions selon
ce protocole sur la même machine.
