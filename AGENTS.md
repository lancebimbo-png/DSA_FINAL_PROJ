# Project context
Java 17 console app with an optional Swing window: an emergency dispatch engine for a CpE 211 (DSA) final project.
Components, all implemented FROM SCRATCH:
- Weighted graph (adjacency list) + Dijkstra, with edge weight update and edge removal
- Binary heap (generic, array-based), used for the incident queue and inside Dijkstra
- Hash table with separate chaining and resizing, for tracking units and incidents by ID
- Design: Design A. Indexed binary heap (with position index) for Dijkstra and incidents.
- Roads are undirected. Dispatch = one Dijkstra from the incident location, then pick the free unit with the smallest distance.

# Hard rules
- NEVER use java.util.PriorityQueue, HashMap, HashSet, TreeMap, or any library replacing core logic.
- Reject negative edge weights. Zero weights are allowed.
- Dijkstra returns "no route" for unreachable nodes.
- Keep code simple and commented. The student must explain every line in an oral defense.
- Do one task at a time. Do not touch files I didn't name.

# Layout
src/  tests/  README.md  ARCHITECTURE.md  BENCHMARK.md  PROMPTS.md