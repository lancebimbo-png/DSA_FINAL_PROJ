# BENCHMARK

## 1. Setup

- Machine: 13th Gen Intel Core i7-13620H (10 cores, up to 4.90 GHz, 24 MB L3 cache), 16 GB RAM, Windows 11
- Java: `openjdk 21.0.12 2026-07-21 LTS` (OpenJDK Runtime Environment Temurin-21.0.12+8, 64-Bit Server VM)
- JVM flags: `-Xms1g -Xmx1g` (fixed heap, so memory readings are comparable)
- Timing: each measurement is the **median of 5 timed runs** after **2 untimed warm-up runs**, using `System.nanoTime`.
- Data: generated with a fixed seed (`BenchData`), once per size, and **both implementations run on the identical input**.
- Correctness: every comparison cross-checks that the baseline and my structure return the same answers (distance arrays, extraction order, lookup results). All checks report OK in the tables below.
- Memory: approximate. Measured as `usedMemory()` after `System.gc()` before and after building each structure. These readings are noisy and can be slightly off for small sizes.
- Reproduce:


```
javac -d out src/*.java tests/Bench*.java
java -Xms1g -Xmx1g -cp out Benchmark
```

The tables in section 3 are from the final run. `benchmark_results.md` is the saved output of another run of the same benchmark, so its numbers differ (see 4.6).

## 2. What is compared, and what N means

| Comparison | My structure | Baseline | N counts | Sizes |
|---|---|---|---|---|
| Routing | `Dijkstra` with the indexed `Heap` | Dijkstra scanning an array for the closest vertex, O(V² + E) | **nodes (V)**, with E ≈ 3V | 1k, 2k, 5k, 10k, 20k |
| Incident queue | `Heap` (max-heap by severity) | Unsorted array, linear scan to extract the top, O(N) per extract | **requests** (insert all, then extract all) | 1k, 5k, 10k, 20k, 50k |
| Entity lookup | `HashTable` (chaining, resizing) | Array with linear search, O(N) per lookup | **entities**, with 10,000 random lookups | 1k, 5k, 10k, 50k, 100k |

Every comparison includes at least one workload with N ≥ 10,000. The baselines are written from scratch with primitive arrays only.

## 3. Results

### Routing (N = nodes; E ≈ 3N)

| N (nodes) | E | baseline O(V²+E) ms | Heap Dijkstra ms | speedup | dist check | mem Δ baseline MB | mem Δ mine MB |
|---:|---:|---:|---:|---:|:---|---:|---:|
| 1,000 | 3,000 | 2.323 | 0.595 | 3.90x | OK | 0.07 | 0.09 |
| 2,000 | 6,000 | 2.657 | 0.364 | 7.30x | OK | 0.15 | 0.28 |
| 5,000 | 15,000 | 15.409 | 1.048 | 14.70x | OK | 0.36 | 0.71 |
| 10,000 | 30,000 | 69.946 | 2.009 | 34.81x | OK | 0.72 | 1.41 |
| 20,000 | 60,000 | 699.570 | 4.951 | 141.30x | OK | 1.45 | 2.82 |

### Incident queue (N = requests; insert all, then extract all)

| N (requests) | baseline unsorted-array ms | Heap ms | speedup | order check | mem Δ baseline MB | mem Δ mine MB |
|---:|---:|---:|---:|:---|---:|---:|
| 1,000 | 1.383 | 1.064 | 1.30x | OK | 0.01 | 0.00 |
| 5,000 | 8.359 | 1.075 | 7.77x | OK | 0.06 | 0.03 |
| 10,000 | 25.929 | 1.805 | 14.36x | OK | 0.11 | 0.06 |
| 20,000 | 102.866 | 3.746 | 27.46x | OK | 0.23 | 0.13 |
| 50,000 | 1638.728 | 10.585 | 154.81x | OK | 0.57 | 0.25 |

### Lookup (N = entities; 10,000 lookups per run)

Lookup time and build time are measured separately.

| N (entities) | baseline lookup ms | HashTable lookup ms | speedup | baseline build ms | HashTable build ms | check | mem Δ baseline MB | mem Δ mine MB |
|---:|---:|---:|---:|---:|---:|:---|---:|---:|
| 1,000 | 1.221 | 0.468 | 2.61x | 0.023 | 0.046 | OK | 0.01 | 0.04 |
| 5,000 | 4.441 | 0.097 | 45.64x | 0.108 | 0.214 | OK | 0.04 | 0.22 |
| 10,000 | 8.622 | 0.151 | 56.98x | 0.053 | 0.149 | OK | 0.08 | 0.44 |
| 50,000 | 49.089 | 0.065 | 758.72x | 0.141 | 1.174 | OK | 0.38 | 2.91 |
| 100,000 | 93.038 | 0.071 | 1306.71x | 0.171 | 2.228 | OK | 0.76 | 5.81 |

## 4. Analysis

### 4.1 Routing: O((V + E) log V) vs O(V² + E)

How much the time grows when N grows (predicted vs measured):

| Step | Predicted baseline (V²) | Measured baseline | Predicted heap | Measured heap |
|---|---:|---:|---:|---:|
| 2k → 5k | 6.25x | 5.80x | about 2.8x | 2.88x |
| 5k → 10k | 4x | 4.54x | about 2.2x | 1.92x |
| 10k → 20k | 4x | 10.0x | about 2.2x | 2.46x |

The heap-based Dijkstra follows the predicted O((V + E) log V) growth closely, and the array-scan baseline follows O(V²) up to 10k nodes. The speedup grows from 3.9x at 1,000 nodes to 141x at 20,000 nodes, because the gap between V² and (V + E) log V widens as V grows. At 1,000 to 2,000 nodes both times are small and dominated by fixed overhead (JIT warm-up, array allocation), so those rows do not show the asymptotic trend.

### 4.2 Incident queue: O(N log N) vs O(N²)

| Step | Predicted baseline (N²) | Measured baseline | Predicted heap | Measured heap |
|---|---:|---:|---:|---:|
| 5k → 10k | 4x | 3.10x | about 2.2x | 1.68x |
| 10k → 20k | 4x | 3.97x | about 2.2x | 2.08x |
| 20k → 50k | 6.25x | 15.9x | about 2.7x | 2.83x |

The heap grows slightly faster than linear, as N log N predicts, while the unsorted array grows roughly quadratically (extracting every request costs about N²/2 scan steps). At N = 1,000 the two are close (1.3x), since the heap's bookkeeping is not worth much at that size. By N = 50,000 the heap is 155x faster (10.6 ms vs 1,639 ms).

### 4.3 Lookup: O(1) expected vs O(N)

The HashTable lookup time stays flat at about 0.07 to 0.15 ms for 10,000 lookups (about 7 to 15 ns per lookup) from 5,000 to 100,000 entities, which matches expected O(1) lookup with a bounded load factor. The linear array grows in proportion to N (10k → 50k is 5.7x, 50k → 100k is 1.9x). The 1,000-entity row (0.468 ms) is slower than the larger sizes because the JIT had not fully warmed up at that size; it is not an algorithmic effect.

The cost of that fast lookup is paid at build time. Building the hash table takes 2.2 ms for 100,000 entities vs 0.17 ms for appending to the plain array, about 13x more, because each `put` allocates a node, boxes the value, and the table resizes as it grows. The build time grows about linearly with N for both, as expected.

### 4.4 Memory

Space is O(V + E) for the graph, O(k) for the heap, and O(T) for the hash table, and the measured memory grows linearly in each case. The constants differ:

- **Graph vs arrays:** about 2x (1.41 vs 0.72 MB at 10,000 nodes). My graph allocates a linked `Edge` object for each direction of each road (object header + three fields), while the baseline uses flat primitive arrays.
- **HashTable vs linear array:** about 7.6x (5.81 vs 0.76 MB at 100,000 entities). Each entry costs a chained node plus a boxed `Integer`, plus the bucket array, which stays at most 75% full.
- **Heap vs unsorted array:** the heap measures *smaller* (0.25 vs 0.57 MB at 50,000). This is not a fair like-for-like: the `Incident` objects are created once and shared by both sides, so the heap's delta is only its reference array, while the baseline's delta is its three parallel `int` arrays.

So the faster structures use more memory in the graph and hash table cases. That is the trade-off for O(log n) and O(1) operations over primitive arrays.

### 4.5 What did not match the simple prediction

The two scan-based baselines grew faster than quadratic at the largest sizes: routing 10k → 20k was 10.0x (predicted 4x) and the queue 20k → 50k was 15.9x (predicted 6.25x). This reproduced in repeated runs (routing at 20k measured 980, 940, and 700 ms across three runs). Dividing the time by the number of scan steps shows the cost per step rose by about 2.5x when the size grew: about 0.70 ns per step at 10,000 nodes vs 1.75 ns at 20,000 for routing, and 0.51 ns at 20,000 requests vs 1.31 ns at 50,000 for the queue. **I did not test the cause.** Three possibilities are CPU cache effects, the laptop CPU lowering its clock speed under sustained load, and JIT compilation behavior in the long scan loops. Cache alone is not an obvious explanation, because the arrays are small (about 1.5 MB or less, see the mem Δ columns) next to a 24 MB L3 cache. The effect appears only in the baselines; the heap and hash table measurements follow their predictions.

### 4.6 Limitations

- Absolute times vary between runs, sometimes a lot. Routing at 20,000 nodes took 700 to 980 ms in the baseline across runs, and in the run saved in `benchmark_results.md` the queue baseline at 50,000 requests took 7,185 ms instead of 1,639 ms. The heap and hash table timings were close in those two runs (for example heap at 50,000 requests: 10.6 ms and 10.5 ms). In a later run with other programs active, most times were higher (heap at 50,000 requests: 14.9 ms) and the heap was slower than the unsorted array at 1,000 requests (1.82 ms vs 1.20 ms), so there is no reliable winner at that size. From 5,000 requests up, and at every size for routing and lookup, my structures were faster in all three runs.
- Memory numbers come from `Runtime` snapshots and are approximate.
- The lookup ids are a best case for my hash table. `BenchData` makes them as `base + i * (odd number)`, and the table uses only the low bits of the id, so they spread perfectly over the buckets. Ids with a pattern in their low bits (for example, all multiples of 1,024) would collide and be slower.
- One routing source (vertex 0) is used per graph size, and the graphs are random sparse graphs with E ≈ 3V. Results on other graph shapes may differ.
- An earlier version of the lookup benchmark timed building the structure together with the lookups, which made the HashTable time appear to grow with N. I noticed because it contradicted O(1), confirmed it by asking the agent to quote the timed code (see PROMPTS.md), and changed the benchmark to time lookups and builds separately. The numbers above are from the corrected version.

## 5. Conclusion

The measurements support the choice made in ARCHITECTURE.md. The heap-based structures beat the simple baselines by 1.3x to 155x on the incident queue and 4x to 141x on routing, with the gap widening as N grows, and the hash table keeps lookups flat at 100,000 entities while the linear array grows proportionally. The price is more memory (about 2x for the graph and about 7.6x for the hash table) and, for the hash table, a more expensive build.
