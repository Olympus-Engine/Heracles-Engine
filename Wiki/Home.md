# Heracles Engine

Heracles is a Java statistics engine for simulation and games. It stores typed values per entity, applies modifiers, runs dependency calculations and resources, advances effects on simulation time, and produces immutable snapshots. Each `HeraclesContext` owns its registry and its entity state.

**Current source version** is `2.0.0`, built for Java 21. Use the local bundle to test it before it becomes available from Maven Central.

| Start here | What you will find |
| --- | --- |
| [Getting started](Getting-Started.md) | Build, install locally, create an entity, and run examples |
| [Definitions, keys, and profiles](Definitions-and-Profiles.md) | Typed keys, entity lifetimes, profile composition, and annotation scanning |
| [Modifiers, dependencies, and resources](Statistics-and-Simulation.md) | Effective values, resource costs, counters, and simulation time |
| [Events and concurrency](Events-and-Concurrency.md) | Event delivery, callbacks, asynchronous commands, and reader views |
| [Persistence and replication](Persistence-and-Replication.md) | Save and restore, custom codecs, HERC v1, and delta cursors |
| [Olympus integration](Olympus-Integration.md) | Prometheus, Nomos, Athena, and Hephaestus |
| [Migration from 1.2.0](Migration-from-1-2.md) | Legacy API migration and changed behavior |
| [API reference and errors](API-Reference.md) | Method groups, lifecycle rules, and common failures |
| [Benchmarks and troubleshooting](Performance-and-Troubleshooting.md) | Reproduce measurements and diagnose integration problems |
| [Maintainer guide](Maintaining-the-Wiki.md) | Wiki synchronization and release candidate checks |

This project is distributed under [Apache License 2.0](../LICENSE).
