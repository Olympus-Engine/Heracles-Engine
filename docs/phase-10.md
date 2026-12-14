# Phase 10 · Stabilisation et version d’essai

Après les essais en jeu, la version est passée à `2.0.0`. La commande `.\gradlew.bat generateCentralBundle` construit `build/libs/bundle.zip` avec la configuration de signature Gradle. [Guide d’envoi manuel](https://central.sonatype.org/publish/publish-portal-upload/)

La version `2.0.0-rc.2` est préparée pour les essais dans un projet consommateur. Les builds contiennent une destination Maven locale dans `build/repos/staging`. La CI exécute les tests et les exemples, sans cible d’envoi à Maven Central.

## Construire et vérifier

```powershell
.\gradlew.bat build :examples:run :examples:runLifecycle generateTrialBundle -PjavaVersion=21
.\gradlew.bat build :examples:run :examples:runLifecycle generateTrialBundle -PjavaVersion=25
```

[Heracles-Engine-2.0.0-rc.2-trial.zip](../build/libs/Heracles-Engine-2.0.0-rc.2-trial.zip) est un fichier généré localement. Le ZIP contient les JAR binaire, sources et Javadoc, le POM et les métadonnées Gradle. La version d’essai est non signée par défaut. Un mainteneur ayant configuré une clé locale peut ajouter `-PsignRelease=true` pour préparer et contrôler des signatures. La publication et la création du tag définitif suivront l’approbation des tests en jeu.

Le POM Maven historique confirme `fr.olympus-engine:Heracles-Engine:1.2.0` et Apache 2.0. La licence retenue par le projet est désormais dans [LICENSE](../LICENSE) et dans les JAR sous `META-INF/LICENSE`. [Coordonnées Maven historiques](https://mvnrepository.com/artifact/fr.olympus-engine/Heracles-Engine/1.2.0) · [Texte officiel Apache](https://www.apache.org/licenses/LICENSE-2.0.txt)

## Vérifications à mener dans le jeu

| Scénario | Résultat attendu |
| --- | --- |
| Création, évolution et destruction d’une entité Prometheus | Même propriétaire pendant l’attachement et handle invalidé à la destruction |
| Paiement Nomos comportant plusieurs ressources | Débit global ou refus sans changement de solde |
| Acquisition, amélioration et retrait d’une compétence Athena | Les conditions lisent la valeur choisie et les effets suivent la source de l’aptitude |
| Admission et arrêt d’une machine Hephaestus | Coût débité une fois par admission et statistiques détachées à la destruction |
| Sauvegarder puis charger avec des délais actifs | Ressources et valeurs restaurées, échéances recalculées à partir de l’horloge de destination |
| Latence et mémoire sur une sauvegarde représentative | Taille des registres, coût des tâches actives et latence de la file relevés sur la machine cible |

Le wiki anglais décrit la migration, les intégrations et les contrats publics. Le fichier de suivi distingue les pistes mesurées des prototypes éventuels. [Wiki](../Wiki/Home.md) · [Optimisations](optimization-backlog.md)

## Résultats de stabilisation

Les 85 tests réussissent sur Java 21 et Java 25. Les exemples de cycle de vie et d’intégration réussissent sur les deux JDK. Un projet Gradle indépendant a résolu les coordonnées de la RC depuis le ZIP extrait, puis chargé ses dépendances et détecté une statistique annotée via ClassGraph sur les deux JDK. Le build produit la Javadoc avec des avertissements de documentation existants.

Le chemin de signature a produit cinq signatures vérifiées avec une clé de test isolée. Le ZIP d’essai livré reste non signé. La synchronisation du wiki a été vérifiée contre un dépôt Git local pour les liens, l’idempotence et la conservation des pages non gérées. [Installation du workflow Wiki](../Wiki/Maintaining-the-Wiki.md)

| Accès typé | Phase 9 | Phase 10 | Allocation en phase 10 |
| --- | ---: | ---: | ---: |
| Lecture par clé | 13,20 ± 8,04 ns/op | 20,96 ± 7,25 ns/op | 0,00028 o/op |
| Écriture par clé | 31,62 ± 15,32 ns/op | 45,86 ± 7,09 ns/op | 0,00062 o/op |

La phase 10 conserve les chemins d’accès de la phase 9. Les intervalles se chevauchent sur ces essais courts à un fork, qui ne suffisent pas à établir une différence de vitesse. La série permet de vérifier que les deux opérations restent proches de zéro allocation. [Mesures de la RC](benchmarks/phase-10/indexed.json) · [Comparatif complet](benchmarks/index.html)
