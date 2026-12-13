# Comparer les phases de Heracles Engine

Ouvrir [index.html](index.html) dans un navigateur. Le rapport fonctionne hors ligne. Il contient **132 mesures**, regroupées en 64 configurations pour les phases 0 à 6. Choisir la référence, la phase cible et la métrique, puis cocher le filtre des tests communs. Chaque score ouvre le détail de ses itérations, sa marge JMH et le lien vers le JSON complet. La recherche accepte aussi le nom Java de la méthode.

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
