# Emergency Dispatch Engine

CpE 211 (Data Structures and Algorithms) Final Project.

A small emergency dispatch engine in Java. Incidents are queued by severity, and the nearest free unit is routed to the most urgent one over a road network. The three core data structures are implemented from scratch, with no `java.util` collections in the core logic:

| Component | Structure | File |
|---|---|---|
| Road network | Weighted undirected graph (adjacency list) + Dijkstra | `src/Graph.java`, `src/Dijkstra.java` |
| Incident queue | Indexed binary heap (supports update and remove) | `src/Heap.java`, `src/HeapItem.java` |
| Tracking incidents and units by id | Hash table with separate chaining and resizing | `src/HashTable.java` |

`src/Dispatcher.java` ties them together. There are two ways to use it on a map of all 26 barangays of Digos City, Davao del Sur: an interactive console menu (`src/Main.java`) and a live window (`src/WindowApp.java`). Both only call `Dispatcher`; they contain no dispatch logic.

The 57 roads join barangays that border each other. They follow a description of the borders, from the Mt. Apo highlands in the north to the Davao Gulf coast in the east, which was not checked against an official map. The positions are drawn by hand and the travel minutes are made up. All of this data is in `src/Town.java`, and `tests/TownTest.java` checks that it is valid.

Five units start on duty: Ambulance 1 at Zone 1 (Poblacion), Fire truck 2 at Tres de Mayo, Ambulance 3 at Dulangan, Police car 4 at Aplaya and Fire truck 5 at Soong. The nearest free unit is sent, whatever its type.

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

In the window a game clock runs from 08:00, and 1 game minute takes 1 real second (Pause stops it):

- Sent units drive along their green route as numbered dots, and the Units panel shows each one's ETA.
- When a unit arrives it is ON SCENE (orange). Press Complete to free it there.
- Every action and arrival is written, with the time, in the Activity log.
- Each incident has a type: Fire, Medical, Crime or Accident.

To try it, act out a landslide: report an incident at Kapatagan, then close both of its roads (Dulangan - Kapatagan and Goma - Kapatagan) and dispatch. The result is "no route". Then reopen the road, select the incident, press Retry, and dispatch again.

The scripted demo dispatches incidents, changes a severity, closes a bridge (an incident becomes "no route"), floods a road (a different unit becomes the fastest), and reopens the bridge (the cut-off incident is retried and reached).

## Run the tests

The tests are plain Java with a `main` method that prints PASS or FAIL per test (no JUnit). There are 170 tests in total, and each program exits with code 1 if any test fails.

```
javac -d out src/*.java tests/*.java
java -cp out HeapTest
java -cp out HashTableTest
java -cp out GraphTest
java -cp out DijkstraTest
java -cp out DispatcherTest
java -cp out TripTest
java -cp out TownTest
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
            the Digos City map (Town), and the front ends (Main, WindowApp with Trip, Demo)
tests/      adversarial tests and the benchmark (HeapTest, HashTableTest, GraphTest, DijkstraTest, DispatcherTest, TripTest, TownTest, Bench*, Benchmark)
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
