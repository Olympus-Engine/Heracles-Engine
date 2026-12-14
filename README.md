# Heracles Engine

A typed Java statistics engine for simulation and games. Heracles manages per-entity values, modifiers, derived statistics, resources, simulation time, events, and snapshots. Each context owns its registry and entity state.

## Install from Maven Central

Add the repository and dependency to your project's `build.gradle`.

```groovy
repositories {
    mavenCentral()
}

dependencies {
    implementation 'fr.olympus-engine:Heracles-Engine:2.0.0'
}
```

## Build Heracles 2.0.0 locally

Heracles targets Java 21. Run the wrapper from the repository root with JDK 21 or 25.

```powershell
.\gradlew.bat build :examples:run :examples:runLifecycle generateTrialBundle -PjavaVersion=21
```

The build produces a local test bundle in `build/libs/Heracles-Engine-2.0.0-trial.zip`. Use the extracted directory as a local Maven repository. [Installation and first example](Wiki/Getting-Started.md)

## Documentation

- [Wiki home](Wiki/Home.md)
- [Definitions, keys, and profiles](Wiki/Definitions-and-Profiles.md)
- [Olympus integration](Wiki/Olympus-Integration.md)
- [Migration from 1.2.0](Wiki/Migration-from-1-2.md)
- [Benchmark dashboard](docs/benchmarks/index.html) and [reproduction commands](docs/benchmarks/README.md)
- [Release candidate validation](docs/phase-10.md) and [optimization backlog](docs/optimization-backlog.md)
- [Changelog](CHANGELOG.md)

## License

Heracles Engine is distributed under the [Apache License 2.0](LICENSE).
