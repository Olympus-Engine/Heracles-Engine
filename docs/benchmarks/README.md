# Comparer les phases de Heracles Engine

Ouvrir [index.html](index.html) dans un navigateur. Le rapport fonctionne hors ligne. Il contient **201 mesures**, regroupées en 101 configurations pour les phases 0 à 10. Choisir la référence, la phase cible et la métrique, puis cocher le filtre des tests communs. Chaque score ouvre le détail de ses itérations, sa marge JMH et le lien vers le JSON complet. La recherche accepte aussi le nom Java de la méthode.

Pour les calculs dérivés, rechercher « chaîne » ou « diamant » en laissant le filtre des tests communs désactivé. Les graphiques comparent la même formule avec 0 %, 10 % et 100 % de lectures précédées d’une écriture. Pour les modificateurs, le menu sous la configuration permet de comparer soit les phases, soit les nombres d’effets dans une phase.

Le tableau regroupe uniquement les mêmes méthodes, paramètres, unités, modes, JVM, options, threads, forks et périodes de chauffe et de mesure. Les barres ont une échelle propre à chaque ligne. L’écart est calculé par rapport à la référence si elle est non nulle. Il ne constitue pas un test de significativité. La charge du poste et l’état de la JVM varient entre campagnes.

## Quelques repères

Temps moyens en **ns/op**. Les tirets signalent les tests indisponibles pour une version.

| Opération | Phase 0 | Phase 1 | Phase 2 | Phase 3 | Phase 4 | Phase 5 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Recherche historique UUID séquentielle | 397,24 | 117,39 | 112,15 | 107,65 | 109,31 | 151,74 |
| Recherche historique UUID aléatoire | 538,42 | 99,26 | 128,74 | 289,12 | 201,70 | 123,36 |
| Lecture typée par clé | — | — | 9,41 | 22,81 | 20,76 | 8,75 |
| Écriture typée par clé | — | — | 8,12 | 11,57 | 14,58 | 21,68 |
| Rattachement et détachement avec cache | — | — | — | 5 641,67 | 1 582,82 | 5 571,19 |
| Réconciliation de profil | — | — | — | 2 427,46 | 2 774,01 | 2 128,68 |

La recherche historique sur 1 000 entités avec 20 statistiques homogènes allouait environ **208 octets par appel en phase 0**. Les deux scénarios restent sous **0,01 octet par appel dès la phase 1**. Le cycle de rattachement avec cache passe de 848 à 864 octets entre les phases 3 et 4. Les marges de latence sont souvent larges, par exemple 201,70 ± 423,48 ns pour la recherche aléatoire en phase 4. Les écarts de temps ne suffisent donc pas à établir des gains ou des régressions.

## Organisation

Chaque phase contient ses données brutes dans `phase-N/`. Les fichiers `nominal.json` et `scale-*.json` viennent des phases 0 et 1. Les recherches historiques complémentaires des phases 2 à 5 sont dans `lookup.json`. Les fichiers `indexed.json`, `assignment.json` et `modifier.json` démarrent respectivement aux phases 2, 3 et 4. La phase 5 ajoute `derived.json` et `resource.json`.

Les mesures complémentaires utilisent le moteur du commit `5d3d176` pour la phase 2 et `96036e5` pour la phase 3, avec les benchmarks de phase 3. Le moteur de phase 2 a été compilé depuis une archive Git et placé en tête du classpath. Les tests de lecture historique et par clé sont communs aux deux versions.

## Reproduire une campagne

Depuis la racine du dépôt sous PowerShell, utiliser le code de la version à mesurer. La recherche historique reprend Corretto 21.0.8, les autres tests HotSpot 21.0.6. Pour conserver les mesures existantes, choisir un dossier inédit avant de relancer JMH. Les commandes ci-dessous indiquent les destinations de la campagne 5.

```powershell
.\gradlew.bat test :benchmarks:installDist
$cp = 'benchmarks/build/install/benchmarks/lib/*'
$dir = 'docs/benchmarks/phase-5'
& "$HOME/.jdks/corretto-21.0.8/bin/java.exe" -cp $cp org.openjdk.jmh.Main ReadBenchmarks.statisticByUuid -p entities=1000 -p statistics=20 -p profile=homogeneous -p order=sequential,random -wi 3 -i 3 -w 500ms -r 500ms -f 2 -jvmArgs '-Xms1g -Xmx1g -XX:+UseG1GC' -prof gc -rf json -rff "$dir/lookup.json"
java -cp $cp org.openjdk.jmh.Main IndexedBenchmarks -wi 3 -i 5 -w 500ms -r 500ms -f 1 -prof gc -rf json -rff "$dir/indexed.json"
java -cp $cp org.openjdk.jmh.Main AssignmentBenchmarks -wi 3 -i 5 -w 500ms -r 500ms -f 1 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/assignment.json"
java -cp $cp org.openjdk.jmh.Main ModifierBenchmarks -wi 3 -i 5 -w 500ms -r 500ms -f 1 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/modifier.json"
java -cp $cp org.openjdk.jmh.Main DerivedBenchmarks -wi 3 -i 5 -w 500ms -r 500ms -f 1 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/derived.json"
java -cp $cp org.openjdk.jmh.Main DerivedBenchmarks -p shape=chain -p invalidationPercent=100 -wi 5 -i 10 -w 500ms -r 500ms -f 2 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/derived_long.json"
java -cp $cp org.openjdk.jmh.Main ResourceBenchmarks -wi 3 -i 5 -w 500ms -r 500ms -f 1 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/resource.json"
node docs/benchmarks/generate.mjs
```

Pour ajouter une phase, créer `docs/benchmarks/phase-N/`, y déposer les fichiers JSON JMH et relancer la dernière commande. Elle reconstruit `results.js` pour la consultation hors ligne. Le formulaire du rapport permet aussi de tester des fichiers localement sans toucher au dépôt.


## Phase 6 — Simulation

Les phases 6 et suivantes reprennent le test UUID de la campagne 5 dans `lookup.json` et deux opérations de `IndexedBenchmarks` dans `indexed.json`. Les autres tests ont deux forks indépendants, soit dix observations par scénario. Le graphique de simulation compare les parts actives au sein de chaque phase.

```powershell
$dir = 'docs/benchmarks/phase-6'
java -cp $cp org.openjdk.jmh.Main 'IndexedBenchmarks.(readKey|writeKey)$' -wi 3 -i 5 -w 500ms -r 500ms -f 1 -prof gc -rf json -rff "$dir/indexed.json"
java -cp $cp org.openjdk.jmh.Main 'SimulationBenchmarks.(updatePopulation|refreshDeadline)$' -wi 3 -i 5 -w 300ms -r 300ms -f 2 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/simulation.json"
java -cp $cp org.openjdk.jmh.Main SimulationBenchmarks.expireDeadline -p threshold=64 -wi 3 -i 5 -w 300ms -r 300ms -f 2 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/expiry.json"
node docs/benchmarks/generate.mjs
```


## Phase 7 — Notifications et commandes

Les mesures communes reprennent le scénario UUID de la campagne 5 et les commandes de simulation de la campagne 6 avec le dossier `phase-7`. Les benchmarks supplémentaires ont deux JVM indépendantes, trois périodes de chauffe et cinq périodes de mesure par JVM. La médiane, l’étendue et la moyenne par JVM sont visibles dans le détail d’une mesure principale. Deux JVM ne suffisent pas à caractériser les latences extrêmes.

```powershell
$dir = 'docs/benchmarks/phase-7'
# Campagne initiale
java -cp $cp org.openjdk.jmh.Main NotificationBenchmarks -wi 3 -i 5 -w 300ms -r 300ms -f 2 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/notification.json"
java -cp $cp org.openjdk.jmh.Main PublicationBenchmarks -wi 3 -i 5 -w 300ms -r 300ms -f 2 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/publication.json"
# Contrôle après modification de la publication
java -cp $cp org.openjdk.jmh.Main 'PublicationBenchmarks|NotificationBenchmarks.drainCommands' -wi 3 -i 5 -w 300ms -r 300ms -f 2 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/incremental.json"
```

Les fichiers `notification.json` et `publication.json` proviennent de la première implémentation de la phase 7. Ces essais ont motivé une correction dans la même phase. Les mesures de la version corrigée pour la file et le pas à vide se trouvent dans `incremental.json`. Relancer les commandes sur le code actuel mesure la version corrigée. Les valeurs d’origine sont conservées dans le dépôt. Rechercher « pas à vide » ou « 32 commandes » dans le rapport pour visualiser les deux séries.

### Contrôle alterné sur 1 000 entités actives

Les essais A et B utilisent les JAR locaux des deux phases en tête du classpath et le même benchmark. Le JAR bêta 1 est issu de la phase 6 (`adfa1df`). Préparer les deux JAR avec Gradle sous Java 21 avant d’exécuter ces commandes. L’ordre 6, 7, 7, 6 réduit l’effet d’une variation progressive de charge. Le rapport affiche ces contrôles sur des lignes distinctes de la série principale.

```powershell
$lib='benchmarks/build/install/benchmarks/lib/*'
foreach ($trial in '6a','7a','7b','6b') {
    $n = [int]::Parse($trial.Substring(0,1))
    $jar = "build/libs/Heracles-Engine-2.0.0-beta.$($n - 5).jar"
    if (!(Test-Path -LiteralPath $jar)) { throw "Missing $jar" }
    $cp = "$jar;$lib"
    java -cp $cp org.openjdk.jmh.Main SimulationBenchmarks.updatePopulation -p activePercent=100 -wi 5 -i 8 -w 500ms -r 500ms -f 1 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "docs/benchmarks/phase-$n/control-$($trial[1]).json" > "build/control-$trial.log"
    if ($LASTEXITCODE) { exit 1 }
}
node docs/benchmarks/generate.mjs
```


## Phase 8 · Sauvegardes et deltas

Les scénarios de sauvegarde mesurent l’encodage, le décodage et la restauration de 1 ou 100 entités comprenant 16 statistiques chacune. Le scénario de delta applique 0, 1 ou 16 écritures à la même entité avant l’export. Chaque scénario a deux JVM et cinq itérations de mesure par JVM. La série de référence pour les clés reprend le protocole précédent.

```powershell
.\gradlew.bat :benchmarks:installDist -PjavaVersion=21
$cp = 'benchmarks/build/install/benchmarks/lib/*'
$dir = 'docs/benchmarks/phase-8'
java -cp $cp org.openjdk.jmh.Main SnapshotBenchmarks -wi 3 -i 5 -w 300ms -r 300ms -f 2 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/snapshot.json"
java -cp $cp org.openjdk.jmh.Main 'IndexedBenchmarks.(readKey|writeKey)$' -wi 3 -i 5 -w 500ms -r 500ms -f 1 -prof gc -rf json -rff "$dir/indexed.json"
node docs/benchmarks/generate.mjs
```

## Phase 9 · Intégrations et optimisation

Les séries de comparaison utilisent HotSpot 21.0.6 et les deux JAR Heracles versionnés, chacun placé en tête du classpath. Placer un JAR `beta.3` construit depuis `d1f60d9` dans `build/libs` et construire la version courante. L’exécution utilise le même artefact JMH pour les deux versions.

```powershell
.\gradlew.bat test :examples:run :benchmarks:installDist -PjavaVersion=21
$lib = 'benchmarks/build/install/benchmarks/lib/*'
foreach ($case in @(@('2.0.0-beta.3', '8'), @('2.0.0-rc.1', '9'))) {
    $version, $phase = $case
    $cp = "build/libs/Heracles-Engine-$version.jar;$lib"
    java -cp $cp org.openjdk.jmh.Main 'SnapshotBenchmarks.(encodeSnapshot|decodeSnapshot|readDelta)$' -p entities=100 -p changedKeys=1 -wi 4 -i 7 -w 300ms -r 300ms -f 2 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "docs/benchmarks/phase-$phase/optimization.json"
}
$dir = 'docs/benchmarks/phase-9'
$cp = $lib
java -cp $cp org.openjdk.jmh.Main RegistryDensityBenchmarks -wi 3 -i 5 -w 300ms -r 300ms -f 2 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/density.json"
java -cp $cp org.openjdk.jmh.Main RegistryDensityBenchmarks -p definitions=1000 -bm thrpt -tu s -wi 3 -i 5 -w 300ms -r 300ms -f 2 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/density-throughput.json"
java -cp $cp org.openjdk.jmh.Main CommandContentionBenchmarks -wi 4 -i 7 -w 300ms -r 300ms -f 2 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff "$dir/commands.json"
foreach ($definitions in 10,100,1000) {
    foreach ($trial in 1,2,3) {
        java -Xms256m -Xmx256m -XX:+UseSerialGC -cp $cp fr.olympus.heracles.benchmarks.RegistryDensityBenchmarks $definitions
    }
}
node docs/benchmarks/generate.mjs
```

La phase 9 reprend aussi les deux commandes de la phase 8 pour `SnapshotBenchmarks` et `IndexedBenchmarks`, avec le dossier `phase-9`. Les échantillons de [heap retenu](phase-9/retained-heap.csv) comparent la mémoire après GC avant et après le rattachement de 10 000 entités. Leur médiane reste une estimation. Le scénario de file concurrente échantillonne des lots entiers, des barrières de producteurs jusqu’à la publication. Le détail affiche les percentiles p50, p95 et p99.

## Phase 10 · Contrôle de la version d’essai

La phase 10 reprend les accès par clé sur la même machine et avec le même protocole que la phase 9. Le rapport rapproche directement les deux mesures.

```powershell
.\gradlew.bat :benchmarks:installDist -PjavaVersion=21
$cp = 'benchmarks/build/install/benchmarks/lib/*'
java -cp $cp org.openjdk.jmh.Main 'IndexedBenchmarks.(readKey|writeKey)$' -wi 3 -i 5 -w 500ms -r 500ms -f 1 -prof gc -rf json -rff docs/benchmarks/phase-10/indexed.json
node docs/benchmarks/generate.mjs
```
