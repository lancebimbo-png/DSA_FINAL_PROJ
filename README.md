# Emergency Dispatch Engine

CpE 211 (Data Structures and Algorithms) Final Project.

A small emergency dispatch engine in Java. Incidents are queued by severity, and the nearest free unit is routed to the most urgent one over a road network. The three core data structures are implemented from scratch, with no `java.util` collections in the core logic:

| Component | Structure | File |
|---|---|---|
| Road network | Weighted undirected graph (adjacency list) + Dijkstra | `src/Graph.java`, `src/Dijkstra.java` |
| Incident queue | Indexed binary heap (supports update and remove) | `src/Heap.java`, `src/HeapItem.java` |
| Tracking incidents and units by id | Hash table with separate chaining and resizing | `src/HashTable.java` |

`src/Dispatcher.java` ties them together. There are two ways to use it on a 10-place example town: an interactive console menu (`src/Main.java`) and a window with a drawn map (`src/WindowApp.java`). Both only call `Dispatcher`; they contain no dispatch logic.

## Requirements

- JDK 17 or newer (developed on OpenJDK Temurin 21; the code compiles with `--release 17`)
- No external libraries

## Build and run

Run from the project root:

```
javac -d out src/*.java
java -cp out Main
```

`Main` is the console menu: it shows a text map and lets you report incidents, dispatch units, and change, close or reopen roads. For the window, or the scripted demo alone:

```
java -cp out WindowApp
java -cp out Demo
```

To try it: report an incident at Farview, close the Hillcrest - Farview road, and dispatch. The result is "no route". Then reopen the road, retry the incident, and dispatch again.

The scripted demo dispatches incidents, changes a severity, closes a bridge (an incident becomes "no route"), floods a road (a different unit becomes the fastest), and reopens the bridge (the cut-off incident is retried and reached).

## Run the tests

The tests are plain Java with a `main` method that prints PASS or FAIL per test (no JUnit). There are 155 tests in total, and each program exits with code 1 if any test fails.

```
javac -d out src/*.java tests/*.java
java -cp out HeapTest
java -cp out HashTableTest
java -cp out GraphTest
java -cp out DijkstraTest
java -cp out DispatcherTest
```

## Run the benchmark

The benchmark compares the from-scratch structures against simple baselines (array-scan Dijkstra, unsorted-array queue, linear-search lookup) on identical seeded inputs. It takes about 2 minutes.

```
javac -d out src/*.java tests/*.java
java -Xms1g -Xmx1g -cp out Benchmark
```

Results and analysis are in `BENCHMARK.md`.

## Project layout

```
src/        the engine (Graph, Dijkstra, Heap, HeapItem, HashTable, Dispatcher, Incident, Unit),
            the example town (Town), and the front ends (Main, WindowApp, Demo)
tests/      adversarial tests and the benchmark (HeapTest, HashTableTest, GraphTest, DijkstraTest, DispatcherTest, Bench*, Benchmark)
ARCHITECTURE.md   two competing designs, critique, and the chosen design with Big-O analysis
BENCHMARK.md      benchmark method, results, and analysis
benchmark_results.md   saved console output of one benchmark run
PROMPTS.md        log of the prompts used with the AI agent and what was verified
AGENTS.md         context and hard rules given to the agent
```

## Design summary

- **Graph:** undirected roads stored in both directions, `int` weights (zero allowed, negative rejected), edge update and removal in O(deg(u)).
- **Dijkstra:** uses the indexed heap with decrease-key, O((V + E) log V).
- **Heap:** array-based, with a position index stored in each item so `update` and `remove` take O(log k).
- **Hash table:** 16 buckets to start, doubles when the load factor passes 0.75, expected O(1) put/get/remove.
- **Dispatch:** one Dijkstra from the incident location, then a scan of the free-unit array, O((V + E) log V + U). If no free unit can reach the incident, it is marked UNREACHABLE and leaves the queue, so it does not block the others. `retryIncident` puts it back after a road reopens or a unit frees up.

See `ARCHITECTURE.md` for the reasoning and `BENCHMARK.md` for measured results.

## AI use

AI was required for this project. The workflow (architecture proposals and critique, test-driven implementation, adversarial benchmarking) is documented in `PROMPTS.md`, including which files AI wrote, the errors found in the AI output and the fixes.
