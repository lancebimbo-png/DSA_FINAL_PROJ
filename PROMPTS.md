# PROMPTS.md: Agent Workflow Log

**Project:** CpE 211 Final Project: emergency dispatch engine (graph + heap + hash table)

**Agent:** OpenCode in VS Code, model DeepSeek V4.1 Flash (free tier)

**Other AI use:** I also used Claude (chat) to help draft prompts, to double-check the agent's output, and to prepare corrected wording for ARCHITECTURE.md. I read and checked everything before it went into the project.

**Modes:** OpenCode **Plan** mode = read-only, analysis only. **Build** mode = can edit files. I use Plan first, and Build only after I have approved what it intends to do.

---

## Entry 0: Setup (no mode)

- Created `AGENTS.md` in the project root with the project context, the hard rules (no `PriorityQueue`, `HashMap`, `HashSet`, `TreeMap`, or any library replacing core logic; reject negative weights; "no route" for unreachable nodes), and the project layout.
- **Problem:** the agent's first answer began with "AGENTS.md was not found", so it worked from my pasted message instead of the file.
- **Fix:** [CONFIRM: moved `AGENTS.md` to the exact folder VS Code has open and restarted the OpenCode session].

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

**What I learned:** [Write one sentence in your own words.]

---

## Entry 4: Adversarial tests for Heap (Plan mode, then Build mode)

**Implementation:** [CONFIRM: I wrote src/Heap.java and src/HeapItem.java myself; if the agent helped with any part, say which part and what it did.]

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

**Implementation:** [CONFIRM: I wrote src/HashTable.java myself; if the agent helped with any part, say which part and what it did.]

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

**Bugs found:** none. I checked that the test list covered collisions, head/middle/tail removal, resize at the 13th insert, and negative keys, and that the fuzz test uses java.util.HashMap only as a reference model. [add anything you checked or changed yourself]

---

## Template for later entries

## Entry N: [task] ([Plan/Build] mode)

**Prompt:** ...

**Result:** ...

**Errors / things I rejected:** ...

**What I changed myself:** ...