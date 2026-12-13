# Performance and troubleshooting

The performance report includes raw JMH JSON, comparisons by phase and scenario, and distribution detail for sampled latency. Open the HTML locally. Compare identical units and scenarios, and check JVM, forks, iterations, machine load and allocation figures. Results with large overlapping intervals require cautious interpretation. [Benchmark report](../docs/benchmarks/index.html) · [Reproduction commands](../docs/benchmarks/README.md)

```powershell
.\gradlew.bat :benchmarks:run -PjavaVersion=21 --args="IndexedBenchmarks.readKey -f 2 -wi 3 -i 5 -prof gc"
```

Cache typed keys and handles on the owning world. Read primitive values directly in hot loops. Subscribe to the relevant statistic or event type. Batch delivery when you need the consolidated result. Capture snapshots off the hottest paths while still observing the owner-thread requirement. The dense registry backend reserves primitive slots for definitions on each entity. With five values and 1,000 definitions, the phase 9 fixture retained about 8.2 KB per entity. Validate density and working set on your own save.

| Symptom | Check |
| --- | --- |
| A discovered definition is absent | Check package name, annotation, supported scan type, and constructor access. |
| A key resolves but read fails | `has` checks assignment. Inspect the active profiles and the attached owner. |
| A resource value differs after a capacity change | Verify the configured capacity policy and whether the input changed before the read. |
| An effect never expires | Advance `update`; deadlines use the context's simulation clock. |
| A queued future stays pending | Call `update` on the owner thread. Avoid joining a future on the same thread that has to drain it. |
| An outside thread reads stale values | Reader views are last published snapshots. A modified owner becomes visible after publication. |
| Snapshot restore rejects a custom value | Register the matching statistic and codec ID before freeze and validate the payload version. |
| A delta cannot apply | Verify the receiver's most recent cursor and generation. If lost, request a full image. |

The optimization backlog distinguishes measured hotspots from candidates that need an isolated experiment. [Optimization proposals](../docs/optimization-backlog.md)
