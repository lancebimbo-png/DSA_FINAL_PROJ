# ARCHITECTURE

## 1. Problem and constraints

- Emergency dispatch: incidents (severity 1-5) arrive, nearest free unit is sent.
- Road network: undirected, non-negative weights, sparse (E ≈ 2-4 × V).
- Design target: up to V = 50,000 nodes, E = 100,000–200,000 edges, 10,000+ incidents, and U response units. The routing benchmark in BENCHMARK.md stops at V = 20,000, so the V = 50,000 figures in this file are estimates, not measurements.

**Symbols (used everywhere below):**

- V = locations, E = road segments, deg(u) = roads at location u
- U = response units, k = incidents currently queued (active)
- T = k + U = entities tracked in the hash table / AVL tree
- m = number of hash buckets (m = Θ(T) because the table resizes)
- All logs are base 2.

**Shared assumptions (both designs):**

- Free units are kept in a separate array. Each unit stores its array position, so removing a dispatched unit (swap with last) and re-adding a released unit are both O(1).
- The hash table doubles when the load factor passes 0.75 and never shrinks, so its memory follows the peak size, not the active size.
- Edges are stored as adjacency lists with no separate edge index, so finding an edge costs O(deg(u)).

## 2. Design A: adjacency list + binary heap + chained hash table

The road network uses an adjacency list. Active incidents live in a binary max-heap ordered by severity. A chained hash table maps incident and unit IDs to their records. Each incident record stores its own heap index, so a severity change or cancellation can find the incident in O(1) and then sift. Units are only in the hash table and the free-unit array (they have no heap index). Dijkstra uses an indexed binary min-heap with decrease-key.

| Operation | Time | Auxiliary space |
|---|---|---|
| Insert incident | expected/amortized O(log k); worst O(T) (collisions or resize) | O(1) amortized |
| Extract highest severity | O(log k) heap + expected O(1) hash delete; worst O(T) | O(1) |
| Lookup by ID | O(1) expected; O(T) worst | O(1) |
| Change incident severity | O(log k) expected (O(1) lookup + sift) | O(1) |
| Retry an unreachable incident | O(log k) expected (O(1) lookup + heap insert) | O(1) amortized |
| Update unit status | O(1) expected | O(1) |
| Edge weight update / removal | O(deg(u)); undirected O(deg(u) + deg(v)) | O(1) |
| Shortest path (indexed heap, decrease-key) | O((V + E) log V) | O(V) |
| Full dispatch (extract + one Dijkstra + scan U) | O((V + E) log V + U); the O(log k) extract is dominated | O(V) |
| Total structure space | O(V + E + k + U) | n/a |

## 3. Design B: adjacency list + unsorted array + AVL tree

The road network uses an adjacency list. Active incidents are appended to an unsorted array, and an AVL tree maps incident and unit IDs to their records (incidents store their array position). Dijkstra's frontier is a plain array scan for the closest unvisited vertex (no heap). With an AVL tree as the frontier it would be O((V + E) log V) as well, but this design deliberately uses the simple array scan.

| Operation | Time | Auxiliary space |
|---|---|---|
| Insert incident | O(log T) (AVL insert + amortized O(1) append) | O(1) amortized |
| Extract highest severity | O(k + log T) (scan, swap with last, AVL delete) | O(1) |
| Lookup by ID | O(log T) guaranteed | O(1) |
| Change incident severity | O(log T) (lookup + O(1) array write) | O(1) |
| Update unit status | O(log T) | O(1) |
| Edge weight update / removal | O(deg(u)); undirected O(deg(u) + deg(v)) | O(1) |
| Shortest path (array-scan frontier) | O(V² + E) | O(V) |
| Full dispatch (extract + one Dijkstra + scan U) | O(k + V² + E + U) | O(V) |
| Total structure space | O(V + E + k + U) | n/a |

## 4. My critique

- Design A strengths / weaknesses:
  - Strengths: O(log k) extraction, O((V + E) log V) sparse-graph routing, and O(1) expected ID lookups.
  - Weaknesses: Harder to implement; the hash table and heap indices must stay in sync on every swap; hash operations are O(T) in the worst case (collisions or a resize), so the bounds are expected/amortized, not guaranteed.

- Design B strengths / weaknesses:
  - Strengths: Simple unsorted array for incidents, and guaranteed O(log T) worst-case lookups and inserts through the AVL tree.
  - Weaknesses: O(k) linear scan to extract the top severity, and quadratic O(V² + E) routing that bottlenecks on large maps. The AVL tree is also the most complex code in either design (rotations, deletion cases).

- Errors I found in the agent's first draft (Entry 1):
  - Lazy-deletion Dijkstra time was written as O(E). That is only the heap size; the time is O(E log V).
  - m (hash bucket count) was used in α = n/m and O(n + m) but never defined.
  - Auxiliary space for Dijkstra was inconsistent between the indexed-heap and lazy-deletion variants.
  - Dispatch (finding the nearest free unit) was not analyzed at all.

- Errors in my own first draft of this file (found by the agent's review in Entry 3, each one verified by me):
  - Design B insert was listed as O(1); the AVL insert makes it O(log T).
  - Design A lookup and update were merged; lookup is O(1) expected but changing a severity is an O(log k) sift.
  - Insert/extract were unconditional O(log k) even though the hash part can be O(T) in the worst case.
  - Design B's Dijkstra frontier was never stated, so the O(V² + E) routing gap was unsupported.
  - n and k were undefined or used with two meanings; edge update/removal had no complexity; a line claimed units map to heap indices (they do not).

## 5. Decision: Design A

- Why:
  - At V = 50,000 and E ≈ 150,000, Design B's O(V² + E) routing takes about 2.5 billion operations per dispatch vs Design A's O((V + E) log V) at about 3.1 million, roughly 800x fewer (an order-of-magnitude estimate).
  - For k = 10,000 incidents, O(log k) extraction (about 14 levels) beats Design B's O(k) linear scan (up to 10,000 checks).

- Trade-offs I accept:
  - Hash worst case O(T): acceptable because the bounded load factor keeps lookups at O(1) when ids spread evenly over the buckets. The hash is only `key mod capacity`, and the capacity is a power of two, so it uses just the low bits of the id. Sequential ids spread perfectly, but ids that are all multiples of a large power of two would share a bucket and degrade toward O(T).
  - Keeping the hash and heap in sync: worth the extra swap logic. Finding an incident's heap position is O(1), changing its severity is O(log k), and it avoids lazy-deletion bloat.

- Dijkstra and dispatch:
  - Dijkstra: indexed binary min-heap, so decrease-key runs in O(log V) in place without stale entries. The O((V + E) log V) bound depends on this decrease-key.
  - Dispatch: run one Dijkstra from the incident node (valid since roads are undirected), then scan the free-unit array in O(U) and send the closest unit.
  - No route: if no free unit can reach the incident, it is marked UNREACHABLE and leaves the queue so it does not block less severe incidents. It stays in the hash table and can be put back in the queue with `retryIncident`.
