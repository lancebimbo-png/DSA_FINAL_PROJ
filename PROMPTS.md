# PROMPTS.md: Agent Workflow Log

**Project:** CpE 211 Final Project: emergency dispatch engine (graph + heap + hash table)

**Agent:** OpenCode in VS Code, model DeepSeek V4.1 Flash (free tier)

**Other AI use:** I also used Claude (chat) throughout. It helped draft prompts, double-check the agent's output, and prepare corrected wording for ARCHITECTURE.md. Claude wrote the first version of src/Graph.java, src/Dijkstra.java, src/Dispatcher.java, src/Incident.java, src/Unit.java, src/Main.java, and the drafts of BENCHMARK.md and README.md, each checked with a randomized test against a simple model before I used it. I wrote src/Heap.java, src/HeapItem.java and src/HashTable.java myself. Where an entry says an error was "caught", it was found while reviewing the agent's output together with Claude, and I checked it against the code myself.

**Understanding check:** I have gone through Graph, Dijkstra, Dispatcher, Heap, and HashTable line by line and can explain and trace them—including addEdge, removeEdge, Dijkstra.run, pathTo, dispatchNext, removeFromFree, siftUp/siftDown, and resize.

**Modes:** OpenCode **Plan** mode = read-only, analysis only. **Build** mode = can edit files. I use Plan first, and Build only after I have approved what it intends to do.

---

## Entry 0: Setup (no mode)

- Created `AGENTS.md` in the project root with the project context, the hard rules (no `PriorityQueue`, `HashMap`, `HashSet`, `TreeMap`, or any library replacing core logic; reject negative weights; "no route" for unreachable nodes), and the project layout.
- **Problem:** the agent's first answer began with "AGENTS.md was not found", so it worked from my pasted message instead of the file.
- **Fix:** Moved AGENTS.md to the exact root folder VS Code had open and restarted the OpenCode session so the agent loaded it automatically.

---

## Entry 1: Two competing architectures (Plan mode)

**Prompt:**

```
Read AGENTS.md. Act as a software architect. Propose TWO competing architectures
for this dispatch engine, as two separate sections.
Design A: adjacency list + binary max-heap for incidents + chained hash table.
Design B: pick a genuinely different alternative for the priority queue and the
entity tracking (e.g. sorted list or unsorted array + AVL tree).
For each design give: the data structure for each of the 3 components, Big-O time
AND space for insert, lookup, edge-weight update, and shortest-path routing,
and honest weaknesses. Do not write code yet. Do not pick a winner.
Output as markdown.
```

**Result:** Design A (adjacency list + binary heap + chained hash table) and Design B (adjacency list with array-scan Dijkstra + unsorted-array queue + AVL tree), each with Big-O tables and weaknesses.

**Errors I caught in the agent's output:**

1. Lazy-deletion Dijkstra was given as "O(E) heap". That is the heap size, not the time. The time is O(E log V).
2. `m` (hash bucket count) was used in α = n/m and O(n + m) but never defined.
3. Auxiliary space for Dijkstra was inconsistent between the indexed-heap and lazy-deletion variants.
4. Neither design analyzed the dispatch step (finding the nearest free unit).

**What I did:** sent these four problems back to the agent (Entry 2).

---

## Entry 2: Corrections (Plan mode, same session)

**Prompt:**

```
Review your own proposal and fix these issues:
1. Lazy-deletion Dijkstra time is O(E log V), not O(E). Correct it.
2. Define m (hash bucket count) where you first use it.
3. Auxiliary space for Dijkstra: state it separately for indexed vs lazy heap.
4. Add a "dispatch" operation: given an incident location, find the nearest free
   unit. Analyze two approaches: (a) one Dijkstra per free unit, (b) one Dijkstra
   from the incident location, then look up each free unit's distance. Give
   time and space for both under Design A.
Output only the corrected sections.
```

**Result:** all four issues fixed.

- Lazy deletion: O(E log V) time, O(E) heap entries.
- `m` = number of buckets, with m = Θ(n) under resizing.
- Auxiliary space stated per variant: O(V) indexed, O(V + E) lazy.
- Dispatch (a), one Dijkstra per free unit: O(U (V + E) log V) with the indexed heap.
- Dispatch (b), one Dijkstra from the incident + scan of free units: O((V + E) log V + U) with the indexed heap. It assumes undirected or symmetric roads.

**My checks:** I verified each corrected bound myself. I found no new errors in this round.

**My decisions:**

- **Design A.** Incident extraction is O(log k) vs O(k) in B, and routing on a sparse road network is O((V + E) log V) vs O(V² + E).
- **Indexed heap for Dijkstra.** I need the heap position index anyway for incident priority changes and cancellations, so one heap implementation serves both.
- **Dispatch approach (b)**, with undirected roads. It is cheaper than (a) by roughly a factor of U.

---

## Entry 3: Agent review of my ARCHITECTURE.md (Plan mode)

**Prompt:**

```
Read ARCHITECTURE.md. Check my Big-O claims for errors and point out anything
unclear or missing. Do not rewrite it, just list problems.
```

**Result:** the agent listed 7 Big-O errors, 7 unclear or missing items, and confirmed what was correct.

**Findings I verified and accepted:**

1. Design B incident insert is not O(1). The AVL insert makes the whole insert O(log T). [FIXED in ARCHITECTURE.md §3]
2. Design A: lookup by ID is O(1) expected, but changing an incident's severity is a heap sift, O(log k). I split lookup, severity change, and unit update into separate rows. [FIXED §2]
3. Hash insert and delete are worst-case O(T) (collisions) and a resize is O(T). I now write "expected/amortized O(log k), worst O(T)". [FIXED §2]
4. Design B's Dijkstra frontier was never specified, so the O(V² + E) routing gap was unsupported. I now state explicitly that B uses an array scan. [FIXED §3]
5. Symbols `n` and `k` were undefined or used with two meanings. I added a symbols block with k, U, T, and m. [FIXED §1]
6. Edge update and edge removal had no complexity stated. Added O(deg(u)). [FIXED §2, §3]
7. A claim that unit IDs map to heap indices was wrong, since units are not in the incident heap. [FIXED §2, §4]

**Also added from the review (missing items):**

- Free-unit array with swap-remove, O(1). [§1]
- Hash table resize and no-shrink behavior. [§1]
- Total space bounds O(V + E + k + U). [§2, §3]

**Findings I checked but treated as minor:**

- Log base and the "14 steps" figure assume log₂. Fine as an order-of-magnitude estimate. Noted in §1 and §5.

**Findings I confirmed were already correct (no change):**

- Dijkstra O((V + E) log V) with an indexed heap, O(V) auxiliary space.
- Section 5 arithmetic: 50,000² = 2.5 billion; 200,000 × log₂ 50,000 ≈ 3.12 million; ratio ≈ 800×.

**Another problem I fixed myself:** my first draft of section 4 described the agent's Entry 1 errors incorrectly (it did not match what the agent actually got wrong). I rewrote it to match Entry 1.

**What I learned:** Even when a design seems obvious, stating every symbol, worst-case bound, and auxiliary structure explicitly is essential to catch hidden complexities like AVL insertion costs or hash collisions.

---

## Entry 4: Adversarial tests for Heap (Plan mode, then Build mode)

**Implementation:** I wrote src/Heap.java and src/HeapItem.java myself without agent code generation, using the agent only to design and write the adversarial tests.

**Plan prompt:**

```
Read AGENTS.md, src/Heap.java and src/HeapItem.java. Do not change any source file.
List the adversarial tests you would write to try to break Heap: heap order
after many random inserts/extracts/updates/removes, duplicate keys, tie-breaking,
update after a key increase and after a decrease, remove of the root / last /
a middle item, extract from an empty heap, growth past the initial capacity,
and heap index consistency after every operation.
Output a numbered list of test cases with the expected result of each.
```

**Plan result:** the agent traced my code, predicted that inserting the same item twice would break index consistency, and listed test cases.

**Build prompt:**

```
Go ahead with the plan. Write the approved tests as plain Java (no JUnit) in
tests/HeapTest.java. Use a main method that runs each test and prints PASS or FAIL
with the test name. Only create that one file, and do not edit anything in src/.
```

**Build result:** created tests/HeapTest.java only (no src/ changes). First run: 35 PASS, 2 FAIL.

**Bugs the tests found in my Heap.java:**

- `update(null)` / `remove(null)` threw NullPointerException instead of IllegalArgumentException.
- Inserting an item already in a heap was accepted and corrupted its heap index.

**What I changed myself:** added null checks to update and remove, and a guard in insert that rejects an item whose heap index is not -1. Re-ran: 37 PASS, 0 FAIL.

**Note:** items must start with heapIndex = -1 for the insert guard to work.

---

## Entry 5: Adversarial tests for HashTable (Plan mode, then Build mode)

**Implementation:** I wrote src/HashTable.java myself without agent code generation.

**Plan prompt:**

```
Read AGENTS.md and src/HashTable.java. Do not change any source file.
List the adversarial tests you would write to try to break HashTable:
keys that collide in the same bucket (e.g. 0, 16, 32), put replacing an existing
value (size must not change), get/containsKey/remove of absent keys, remove from the
head / middle / tail of a chain, remove the only node in a bucket, negative keys and
Integer.MIN_VALUE / MAX_VALUE, resize triggering exactly when size/capacity exceeds
0.75 (the 13th insert for 16 buckets), all entries still reachable after one resize
and after several resizes, collision chains intact after a resize, null values,
size/isEmpty consistency, and a randomized fuzz test against java.util.HashMap
used only as a reference model inside the tests.
Output a numbered list of test cases with the expected result of each.
```

**Plan result:** the agent listed 31 test cases covering collisions, replacement, absent keys, head/middle/tail removal, negative and MIN/MAX keys, exact resize thresholds (13th, 25th, 49th, 97th insert), chain integrity after resize, null values, and a HashMap-based fuzz test.

**Build prompt:**

```
Go ahead with the plan. Write the approved tests as plain Java (no JUnit) in
tests/HashTableTest.java. Use a main method that runs each test and prints PASS or FAIL
with the test name. Only create that one file, and do not edit anything in src/.
```

**Build result:** created tests/HashTableTest.java only (no src/ changes). Run: 31 PASS, 0 FAIL.

**Bugs found:** none. I checked that the test list covered collisions, head/middle/tail removal, resize at the 13th insert, and negative keys, and that the fuzz test uses java.util.HashMap only as a reference model.

---

## Entry 6: Graph implementation (written with Claude, not the OpenCode agent)

**Implementation:** I asked Claude (chat) to write src/Graph.java because of the Dec 19 deadline. Claude checked it with a randomized test against an adjacency-matrix model (200 rounds x 400 operations) before I used it.

**Design choices I specified:** undirected roads stored twice, int weights, zero allowed, negative weights / self-loops / bad vertices throw IllegalArgumentException, duplicate addEdge returns false, own linked Edge nodes (no ArrayList).

---

## Entry 7: Adversarial tests for Graph (Plan mode, then Build mode)

**Plan prompt:**

```
Read AGENTS.md and src/Graph.java. Do not change any source file.
List the adversarial tests you would write to try to break Graph: addEdge on an
existing edge (returns false, no change), negative weight rejected in addEdge and
updateWeight, zero weight allowed, self-loop and out-of-range vertices rejected,
updateWeight changes both directions, removeEdge removes both directions and
decrements edgeCount, removing head/middle/tail edges of a list, removing a missing
edge, getWeight and hasEdge on absent edges, edgeCount consistency, and a randomized
fuzz test against a simple adjacency-matrix model inside the tests.
Output a numbered list of test cases with the expected result of each.
```

**Plan result:** 36 cases covering the constructor, add/update/remove edge cases, error precedence (range, self-loop, negative weight, duplicate), head/middle/tail removal, getWeight/hasEdge, edgeCount consistency, a structural invariant (total list nodes = 2 x edgeCount), and a fuzz test. I checked its precedence expectations against the code. It also noticed that addEdge(0,0,w) throws but removeEdge(0,0) returns false; I kept this because a self-loop can never exist.

**Build prompt:**

```
Go ahead with the plan. Write the approved tests as plain Java (no JUnit) in
tests/GraphTest.java with a main method that prints PASS or FAIL per test.
Only create that one file, and do not edit anything in src/.
```

**Build result:** created tests/GraphTest.java only. Run: 36 PASS, 0 FAIL. No bugs found.

---

## Entry 8: Dijkstra implementation (written with Claude, not the OpenCode agent)

**Implementation:** Claude wrote src/Dijkstra.java using my Heap (indexed heap with decrease-key via update) and Graph. Claude checked it on 600 random graphs against Floyd-Warshall (distances, reachability, and that each returned path is made of real edges whose weights sum to the distance).

---

## Entry 9: Adversarial tests for Dijkstra (Plan mode, then Build mode)

**Plan prompt:**

```
Read AGENTS.md, src/Dijkstra.java, src/Graph.java and src/Heap.java. Do not change any source file.
List the adversarial tests you would write to try to break Dijkstra: unreachable
vertices (dist == INF, reachable false, pathTo null), source with no edges, single-vertex
graph, source out of range, zero-weight edges and zero-weight cycles, multiple equal-length
paths, a shorter path found only through a longer first edge (relaxation/update), a
long chain, a star, a complete graph, paths that must be correct after updateWeight and
removeEdge on the Graph, pathTo validity (consecutive edges exist, weights sum to dist),
and a randomized fuzz test against a simple O(V^2) array Dijkstra or Floyd-Warshall model
inside the tests.
Output a numbered list of test cases with the expected result of each.
```

**Plan result:** 27 cases. Errors and gaps I caught in it:

- Test 5 showed that Result.reachable/pathTo threw ArrayIndexOutOfBoundsException for a bad vertex while run() threw IllegalArgumentException. I added a bounds check (checkVertex) to Result.
- The plan claimed the 2,001-vertex chain test exercises heap growth. On a chain the heap holds only about 2 vertices at a time. The star and complete-graph tests are the ones that grow the heap.
- The fuzz model must use a long matrix with Long.MAX_VALUE as the "no edge" marker so Integer.MAX_VALUE weights do not clash with it.

**Build prompt:**

```
Go ahead with the plan. Write the approved tests as plain Java (no JUnit) in
tests/DijkstraTest.java with a main method that prints PASS or FAIL per test.
Notes: Result.reachable and Result.pathTo now throw IllegalArgumentException for an
out-of-range vertex (update test 5 to expect that). Use a long matrix with
Long.MAX_VALUE as the no-edge marker in the fuzz models, and check for it before adding.
Only create that one file, and do not edit anything in src/.
```

**Build result:** created tests/DijkstraTest.java only. First run: 26 PASS, 1 FAIL (the out-of-range Result query, because my src/Dijkstra.java did not yet have the bounds check). After adding checkVertex to Result: 27 PASS, 0 FAIL.

---

## Entry 10: Dispatcher and demo (written with Claude, not the OpenCode agent)

**Implementation:** Claude wrote src/Dispatcher.java, Incident.java, Unit.java and Main.java. The Dispatcher ties the three structures together: a Heap of queued incidents (most severe first, ties by earlier arrival), HashTables for incidents and units by id, a free-unit array with O(1) swap-remove, and one Dijkstra from the incident followed by a scan of free units (dispatch approach (b) from ARCHITECTURE.md). Claude checked it with a randomized test of 300 scenarios (about 27,000 dispatches) against an independent Floyd-Warshall model: correct incident order, correct nearest unit, valid routes, "no route" exactly when expected, and consistent counts and lookups. I ran the Main demo and the output matched.

---

## Entry 11: Benchmark design and implementation (Plan mode, then Build mode)

**Plan prompt:**

```
Read AGENTS.md, ARCHITECTURE.md and the files in src/. Do not change any file.
Design a benchmark for this project, to live in tests/ only. Propose:
1. A seeded synthetic data generator: random connected sparse graph (V nodes, about 3V
   edges, weights 1-20, with a spanning chain so it is connected), random incidents
   (severity 1-5), random entity ids.
2. Three baselines written from scratch (no java.util collections in the baselines
   either): Dijkstra that scans an array for the next closest vertex (O(V^2 + E)),
   an unsorted-array priority queue with a linear scan to extract the max, and an
   array with linear search for lookup.
3. Benchmark runner: three comparisons on identical inputs per size
   (routing at V = 1k, 2k, 5k, 10k, 20k; incident queue insert-all then extract-all at
   N = 1k, 5k, 10k, 20k, 50k requests; lookup with N = 1k, 5k, 10k, 50k, 100k entities and
   10,000 random lookups). Each timing: warm-up runs, then the median of 5 runs
   using System.nanoTime. Consume results so the JIT cannot drop the work.
4. Correctness cross-check: the baseline and my structure must return the same answers
   (e.g. total distance checksum, same extraction order by severity, same lookup results).
5. Memory: Runtime.totalMemory() - freeMemory() after System.gc(), before and after
   building each structure.
6. Output: a markdown table per comparison, printed to the console, stating whether N
   counts nodes or requests/entities.
List the files you would create and what each contains. Keep total runtime under 2 minutes.
```

**Plan result:** a design with BenchData, BenchBaselines, BenchChecks and Benchmark. Error caught: it planned to dedupe edge pairs with `HashTable<Integer,Boolean>`, but my HashTable has one type parameter (int keys), so the correct type is `HashTable<Boolean>`. My own additions: 2 warm-up runs instead of 1, and saving the output to a file.

**Build prompt, step 1:**

```
Go ahead with the plan, in two steps. This is step 1: create ONLY
tests/BenchData.java, tests/BenchBaselines.java and tests/BenchChecks.java.
Corrections: HashTable has ONE type parameter (HashTable<V>, int keys), so use
HashTable<Boolean> for the edge pair-set, keyed by u * V + v with u < v.
Do not create Benchmark.java yet. Do not edit anything in src/.
```

**Build prompt, step 2:**

```
Step 2: create ONLY tests/Benchmark.java as planned.
Changes: use 2 untimed warm-up runs (not 1) before the 5 timed runs. Print all
three tables to the console in markdown. Do not edit anything in src/ or in the
files from step 1 unless something does not compile, and tell me if you do.
```

**Result:** all cross-checks OK, the full run takes about 2 minutes. The queue baseline at 20,000 requests looked 4 to 5 times too slow in my first run; on rerunning it fit the trend, so it was machine noise. I reran and used the cleaner run.

---

## Entry 12: Finding a flaw in the lookup benchmark (Plan mode, then Build mode)

**Problem noticed (flagged by Claude while analyzing my results, then verified by me):** in the first results, the HashTable lookup time grew almost linearly with N (0.355 ms at 10,000 entities to 3.88 ms at 100,000) even though the number of lookups was fixed at 10,000. That contradicts O(1) lookup.

**Plan prompt:**

```
Read tests/Benchmark.java. Do not change any file.
For the lookup comparison, show me the exact lines inside the timed region
(between the two System.nanoTime calls) for the HashTable side and for the
linear-array side. Answer these questions:
1. Does the HashTable timed region include building the table (the put calls),
   or only the 10,000 get calls?
2. Does the linear-array timed region include building it, or only the 10,000 gets?
3. Is the table built once per size outside the timer, or rebuilt inside every timed run?
Quote the relevant lines of code in your answer.
```

**Result:** the agent quoted the code. Both sides were timed as "build the structure, then do 10,000 lookups", so the "HashTable ms" column was dominated by build time at large N. The agent's original design timed build and lookup together; it was only caught because the trend contradicted the O(1) prediction.

**Build prompt (fix):**

```
Change ONLY the lookup comparison in tests/Benchmark.java. Do not edit src/, any other
test file, or the routing and queue comparisons.
Currently the timed region rebuilds the table/array and then does the 10,000 lookups.
New behavior, for both HashTable and LinearLookupArray:
1. Build the structure ONCE per size, outside any timer.
2. Time only the 10,000 get calls (2 warm-ups, median of 5, same medianMs helper).
3. Separately time the build (new structure + all put calls) with the same median method.
Table columns: N (entities) | lookups | baseline lookup ms | HashTable lookup ms | speedup
| baseline build ms | HashTable build ms | lookup check | mem delta baseline MB | mem delta actual MB.
Keep the correctness check and memory measurements. Tell me exactly which lines changed.
```

**Result:** only lookupBenchmark() changed; I recompiled and reran it myself. After the fix, HashTable lookup time is flat at about 0.07 to 0.15 ms for 10,000 lookups from 5,000 to 100,000 entities, while the linear array grows with N, and build time is reported separately. The corrected numbers are in BENCHMARK.md.

---

## Entry 13: BENCHMARK.md (written with Claude, not the OpenCode agent)

**What happened:** Claude wrote BENCHMARK.md from the final benchmark results. I filled in my machine specs (CPU, RAM, Java version) and checked the tables against benchmark_results.md. Claude's first draft explained the faster-than-quadratic growth of the baselines at large sizes as the arrays outgrowing the CPU cache. After I put in my CPU's actual cache sizes (24 MB L3, about 2 MB L2 per core), that explanation was no longer clearly supported, so the final text lists several possible causes (cache, CPU clock speed under sustained load, JIT behavior) and states plainly that the cause was not tested.

---

## Entry 14: Final pass over the project (Claude Code in VS Code, model Claude Opus 5.5)

**Prompt:**

```
i have here the DSA_FINAL_PROJ. and i want you to finished everything and polish it
```

**What Claude Code found and changed:**

- **Design gap:** an incident marked UNREACHABLE could never be dispatched again, even after the road reopened. Claude added `retryIncident` to src/Dispatcher.java and two steps to the src/Main.java demo (the bridge reopens, and incident #103 is reached).
- **Missing tests:** the Dispatcher test described in Entry 10 was never saved in the repo. Claude wrote tests/DispatcherTest.java: 23 directed tests and a fuzz test of 300 random scenarios against an array and Floyd-Warshall model.
- **README.md** was in src/; it is now in the project root, with the Java version, test list and layout corrected.
- **ARCHITECTURE.md:** it said the benchmark goes up to V = 50,000, but routing is measured up to 20,000. It also credited a "good hash function", but the hash is only `key mod capacity`. Both were corrected.
- **BENCHMARK.md:** added the limitation that the generated lookup ids are a best case for the hash table. Claude also reran the benchmark: all cross-checks were OK, but the heap lost to the unsorted array at 1,000 requests in that run, so the claim that every comparison always went the same way was corrected. The results tables were not changed.
- **PROMPTS.md:** removed two duplicated passages (Entries 5 and 9) and added this entry.

**Result:** HeapTest 37, HashTableTest 31, GraphTest 36, DijkstraTest 27, DispatcherTest 24: 155 PASS, 0 FAIL. To check that the new tests can fail, Claude put four different bugs into a copy of Dispatcher.java; DispatcherTest failed for all four.

---

## Entry 15: Interactive menu and window (Claude Code in VS Code, plan first, then build)

**Prompt:**

```
can we make this interesting so like when i run this there is a interaction or something or like there is a view
```

**Plan result:** Claude offered a console menu, a Swing window, or both. I chose both and approved the plan.

**Build result:** Claude wrote src/Town.java (shared town data), src/WindowApp.java (the window) and a new src/Main.java (the console menu), and moved the old scripted demo to src/Demo.java. Graph, Dijkstra, Heap, HashTable and Dispatcher were not changed.

**Error found:** the first version of WindowApp crashed on opening with a NullPointerException, because the map panel was created before the dropdown it uses. Claude found this when testing the window and fixed it by changing the order of the fields.

**Checks run by Claude:** all 155 tests still pass, the demo output is identical to before the move, the console menu was run with scripted input covering every option plus invalid input, and a script pressed the window's buttons and saved screenshots. These two views have no automated tests in tests/.

---

## Entry 16: Digos City version with a live clock (Claude Code in VS Code, plan first, then build)

**Prompt:**

```
polish all yk, i live in the philippines in digos and i really want it to be person friendly its like its hands-on on whereabout of the what is happenening
```

**Plan result:** Claude asked three questions. I chose Digos barangays as the places, units that move on the map with an activity log, and incident types (Fire, Medical, Crime, Accident). Then I approved the plan.

**Build result:**
- The ten places in src/Town.java are now Digos barangays. The roads and minutes are the same as before, so every route and test result is unchanged. The map is a diagram, not true geography.
- New src/Trip.java works out where a moving unit is and its ETA, with tests in tests/TripTest.java (9 PASS).
- src/WindowApp.java now has a game clock, moving units, a units panel, a time-stamped activity log and incident types.
- Graph, Dijkstra, Heap, HashTable, Dispatcher, Incident and Unit were not changed.

**Design choices:** Complete is refused until the unit has arrived. A unit whose incident is cancelled goes back to its starting place, because that is what Dispatcher.cancelIncident does.

**Errors found:** the first version of Complete crashed. It asked for the incident's name after completeIncident had already removed it. Claude found this with a script that pressed the window's buttons, and fixed it by reading the name first. The same script showed long log lines being cut off, so line wrapping was turned on.

**Checks run by Claude:**
- All 164 tests pass.
- The demo output is the same as before except for the place names.
- A script ran a full scenario in the window, with screenshots.
- The real window was run with its clock.
- The console map was checked with the new names.

---

## Entry 17: All 26 barangays of Digos City (Claude Code in VS Code, plan first, then build)

**Prompt:** I pasted the list of the 26 barangays of Digos City.

**Plan result:** Claude asked whether to put all 26 on the map, and whether I knew which barangays border each other. I chose all 26 and pasted a description of the borders, grouped by area: highlands, the western and central inland belt, the Poblacion, and the coast. I did not check that description against an official map. Then I approved the plan.

**Build result:**
- src/Town.java has all 26 barangays and 57 roads, one for each pair of neighbors in the description. Claude placed the barangays by hand, west to east and north to south, and a script moved them a little to reduce crossing roads. Two crossings are left, because of how the borders connect. Each road's minutes come from its length on the map and are made up.
- There are now 5 units: 2 ambulances, 2 fire trucks and a police car.
- The window draws places as circles with names.
- The console shows a "Where things are" list instead of the old text map, and you choose a road in two steps: first the barangay, then one of its roads.
- The demo now has a landslide that closes both roads into Kapatagan.
- New tests/TownTest.java checks the map data: 26 places, valid roads, no duplicates, everything connected, and units placed (6 PASS).
- Graph, Dijkstra, Heap, HashTable, Dispatcher, Incident and Unit were not changed.

**Checks run by Claude:**
- All 170 tests pass.
- Every demo heading was checked against the output.
- A script ran a scenario in the window: a landslide, no route, reopening and retrying, and units arriving.
- The console was run with scripted input, including invalid input.
