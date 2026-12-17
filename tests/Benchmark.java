// Benchmark.java: console benchmark for the project's three core structures.
// Uses seeded inputs from BenchData and from-scratch baselines from BenchBaselines.
public class Benchmark {

    private static final int WARMUP_RUNS = 2;
    private static final int TIMED_RUNS = 5;
    private static final int ROUTING_SOURCE = 0;
    private static final double BYTES_PER_MB = 1024.0 * 1024.0;

    // Keeps results observable to the JIT without adding a collection dependency.
    private static volatile long SINK;

    // Same total order as Dispatcher's incident queue: severity desc, arrival asc.
    private static final java.util.Comparator<Incident> INCIDENT_ORDER =
            new java.util.Comparator<Incident>() {
                @Override
                public int compare(Incident a, Incident b) {
                    if (a.severity != b.severity) {
                        return Integer.compare(b.severity, a.severity);
                    }
                    return Long.compare(a.arrival, b.arrival);
                }
            };

    @FunctionalInterface
    private interface Timed {
        void run() throws Exception;
    }

    public static void main(String[] args) throws Exception {
        System.out.println("# Benchmark results");
        System.out.println("Warm-up runs: " + WARMUP_RUNS
                + ", timed runs: " + TIMED_RUNS + " (median reported)");

        routingBenchmark();
        incidentQueueBenchmark();
        lookupBenchmark();

        System.out.println();
        System.out.println("Checksum sink: " + SINK);
    }

    // ---------------------------------------------------------------
    // Timing, median, memory, and table helpers.
    // ---------------------------------------------------------------
    private static double medianMs(Timed op) throws Exception {
        long[] times = new long[TIMED_RUNS];
        for (int i = 0; i < WARMUP_RUNS; i++) {
            op.run();
        }
        for (int i = 0; i < TIMED_RUNS; i++) {
            long start = System.nanoTime();
            op.run();
            long end = System.nanoTime();
            times[i] = end - start;
        }
        sortSmall(times);
        return times[2] / 1_000_000.0;
    }

    // Insertion sort for the five recorded times; no java.util arrays helper.
    private static void sortSmall(long[] a) {
        for (int i = 1; i < a.length; i++) {
            long key = a[i];
            int j = i - 1;
            while (j >= 0 && a[j] > key) {
                a[j + 1] = a[j];
                j--;
            }
            a[j + 1] = key;
        }
    }

    private static long usedMemory() {
        System.gc();
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }

    private static double deltaMb(long before, long after) {
        return (after - before) / BYTES_PER_MB;
    }

    private static double speedup(double baselineMs, double actualMs) {
        return actualMs == 0.0 ? 0.0 : baselineMs / actualMs;
    }

    private static String checkCell(BenchChecks.CheckResult result) {
        return (result.ok ? "OK " : "MISMATCH ") + result.detail;
    }

    private static long distanceChecksum(long[] dist) {
        long sum = 0L;
        for (int i = 0; i < dist.length; i++) {
            if (dist[i] != Dijkstra.INF && dist[i] != BenchBaselines.INF) {
                sum += dist[i];
            }
        }
        return sum;
    }

    // ---------------------------------------------------------------
    // Structure builders (measured separately from the timed operations).
    // ---------------------------------------------------------------
    private static Graph buildGraph(BenchData.GraphData data) {
        Graph g = new Graph(data.vertexCount);
        for (int i = 0; i < data.edgeCount(); i++) {
            g.addEdge(data.edgeU[i], data.edgeV[i], data.edgeWeight[i]);
        }
        return g;
    }

    private static Incident[] createIncidents(BenchData.IncidentData data) {
        Incident[] incidents = new Incident[data.size()];
        for (int i = 0; i < incidents.length; i++) {
            incidents[i] = new Incident(data.id[i], data.severity[i], data.location[i], i);
        }
        return incidents;
    }

    private static Heap<Incident> buildIncidentHeap(Incident[] incidents) {
        Heap<Incident> heap = new Heap<>(INCIDENT_ORDER);
        for (int i = 0; i < incidents.length; i++) {
            heap.insert(incidents[i]);
        }
        return heap;
    }

    private static BenchBaselines.UnsortedArrayMaxQueue buildQueue(BenchData.IncidentData data) {
        BenchBaselines.UnsortedArrayMaxQueue q =
                new BenchBaselines.UnsortedArrayMaxQueue(data.size());
        for (int i = 0; i < data.size(); i++) {
            q.insert(data.id[i], data.severity[i], i);
        }
        return q;
    }

    private static HashTable<Integer> buildHash(BenchData.LookupData data) {
        HashTable<Integer> table = new HashTable<>();
        for (int i = 0; i < data.size(); i++) {
            table.put(data.key[i], Integer.valueOf(data.value[i]));
        }
        return table;
    }

    private static BenchBaselines.LinearLookupArray buildLookupArray(BenchData.LookupData data) {
        BenchBaselines.LinearLookupArray array =
                new BenchBaselines.LinearLookupArray(data.size());
        for (int i = 0; i < data.size(); i++) {
            array.put(data.key[i], data.value[i]);
        }
        return array;
    }

    // ---------------------------------------------------------------
    // Comparison 1: routing. N counts nodes (vertices).
    // ---------------------------------------------------------------
    private static void routingBenchmark() throws Exception {
        int[] sizes = {1000, 2000, 5000, 10000, 20000};

        System.out.println();
        System.out.println("### Routing (N = nodes; E is about 3N)");
        System.out.println("| N (nodes) | E | baseline O(V^2+E) ms | Heap Dijkstra ms | speedup | dist check | mem delta baseline MB | mem delta actual MB |");
        System.out.println("|---:|---:|---:|---:|---:|:---|---:|---:|");

        for (int n : sizes) {
            BenchData.GraphData data = BenchData.graph(n);

            long beforeActual = usedMemory();
            Graph graph = buildGraph(data);
            long afterActual = usedMemory();

            long beforeBaseline = usedMemory();
            BenchBaselines.ArrayScanDijkstra baseline = BenchBaselines.dijkstraFor(data);
            long afterBaseline = usedMemory();
            SINK += graph.edgeCount() + baseline.edgeCount;

            Dijkstra.Result actualResult = Dijkstra.run(graph, ROUTING_SOURCE);
            long[] baselineDist = baseline.run(ROUTING_SOURCE);
            BenchChecks.CheckResult check = BenchChecks.distances(actualResult.dist, baselineDist);
            SINK += distanceChecksum(actualResult.dist);

            final Graph timedGraph = graph;
            final BenchBaselines.ArrayScanDijkstra timedBaseline = baseline;
            double actualMs = medianMs(() -> {
                Dijkstra.Result r = Dijkstra.run(timedGraph, ROUTING_SOURCE);
                SINK += distanceChecksum(r.dist);
            });
            double baselineMs = medianMs(() -> {
                long[] d = timedBaseline.run(ROUTING_SOURCE);
                SINK += distanceChecksum(d);
            });

            System.out.printf("| %,d | %,d | %.3f | %.3f | %.2fx | %s | %.2f | %.2f |%n",
                    n, data.edgeCount(), baselineMs, actualMs,
                    speedup(baselineMs, actualMs), checkCell(check),
                    deltaMb(beforeBaseline, afterBaseline),
                    deltaMb(beforeActual, afterActual));
        }
    }

    // ---------------------------------------------------------------
    // Comparison 2: incident queue. N counts requests.
    // ---------------------------------------------------------------
    private static void incidentQueueBenchmark() throws Exception {
        int[] sizes = {1000, 5000, 10000, 20000, 50000};

        System.out.println();
        System.out.println("### Incident queue (N = requests; insert-all then extract-all)");
        System.out.println("| N (requests) | baseline unsorted-array ms | Heap ms | speedup | order check | mem delta baseline MB | mem delta actual MB |");
        System.out.println("|---:|---:|---:|---:|:---|---:|---:|");

        for (int n : sizes) {
            BenchData.IncidentData data = BenchData.incidents(n, 1000);
            Incident[] incidents = createIncidents(data);

            long beforeActual = usedMemory();
            Heap<Incident> heapForMemory = buildIncidentHeap(incidents);
            long afterActual = usedMemory();

            // Extraction resets each incident's heap index so the input can be reused.
            while (!heapForMemory.isEmpty()) {
                Incident inc = heapForMemory.extractTop();
                SINK += inc.id + inc.severity + inc.arrival;
            }

            long beforeBaseline = usedMemory();
            BenchBaselines.UnsortedArrayMaxQueue queueForMemory = buildQueue(data);
            long afterBaseline = usedMemory();
            SINK += queueForMemory.size;

            // Correctness: compare the full extraction order.
            int[] actualId = new int[n];
            int[] actualSeverity = new int[n];
            int[] actualArrival = new int[n];
            int[] baselineId = new int[n];
            int[] baselineSeverity = new int[n];
            int[] baselineArrival = new int[n];
            int[] out = new int[3];

            Heap<Incident> checkHeap = buildIncidentHeap(incidents);
            for (int i = 0; i < n; i++) {
                Incident inc = checkHeap.extractTop();
                actualId[i] = inc.id;
                actualSeverity[i] = inc.severity;
                actualArrival[i] = (int) inc.arrival;
            }
            BenchBaselines.UnsortedArrayMaxQueue checkQueue = buildQueue(data);
            for (int i = 0; i < n; i++) {
                checkQueue.extractMax(out);
                baselineId[i] = out[0];
                baselineSeverity[i] = out[1];
                baselineArrival[i] = out[2];
            }
            BenchChecks.CheckResult check = BenchChecks.queueOrder(
                    actualId, actualSeverity, actualArrival,
                    baselineId, baselineSeverity, baselineArrival);

            final Incident[] timedIncidents = incidents;
            final int[] timedId = data.id;
            final int[] timedSeverity = data.severity;
            double actualMs = medianMs(() -> {
                Heap<Incident> h = new Heap<>(INCIDENT_ORDER);
                for (int i = 0; i < timedIncidents.length; i++) {
                    h.insert(timedIncidents[i]);
                }
                while (!h.isEmpty()) {
                    Incident inc = h.extractTop();
                    SINK += inc.id + inc.severity + inc.arrival;
                }
            });
            double baselineMs = medianMs(() -> {
                BenchBaselines.UnsortedArrayMaxQueue q =
                        new BenchBaselines.UnsortedArrayMaxQueue(timedId.length);
                for (int i = 0; i < timedId.length; i++) {
                    q.insert(timedId[i], timedSeverity[i], i);
                }
                int[] scratch = new int[3];
                while (q.extractMax(scratch)) {
                    SINK += scratch[0] + scratch[1] + scratch[2];
                }
            });

            System.out.printf("| %,d | %.3f | %.3f | %.2fx | %s | %.2f | %.2f |%n",
                    n, baselineMs, actualMs, speedup(baselineMs, actualMs), checkCell(check),
                    deltaMb(beforeBaseline, afterBaseline),
                    deltaMb(beforeActual, afterActual));
        }
    }

    // ---------------------------------------------------------------
    // Comparison 3: lookup. N counts entities; lookups are fixed at 10,000.
    // ---------------------------------------------------------------
    private static void lookupBenchmark() throws Exception {
        int[] sizes = {1000, 5000, 10000, 50000, 100000};

        System.out.println();
        System.out.println("### Lookup (N = entities; 10,000 lookups per run)");
        System.out.println("| N (entities) | lookups | baseline lookup ms | HashTable lookup ms | speedup | baseline build ms | HashTable build ms | lookup check | mem delta baseline MB | mem delta actual MB |");
        System.out.println("|---:|---:|---:|---:|---:|---:|---:|:---|---:|---:|");

        for (int n : sizes) {
            BenchData.LookupData data = BenchData.lookup(n);

            // Build once per size, outside every timer; reuse for memory, checks, and lookups.
            long beforeActual = usedMemory();
            HashTable<Integer> table = buildHash(data);
            long afterActual = usedMemory();

            long beforeBaseline = usedMemory();
            BenchBaselines.LinearLookupArray array = buildLookupArray(data);
            long afterBaseline = usedMemory();
            SINK += table.size() + array.size;

            // Correctness: every lookup result must match.
            int[] actualResult = new int[BenchData.LOOKUP_COUNT];
            int[] baselineResult = new int[BenchData.LOOKUP_COUNT];
            for (int q = 0; q < BenchData.LOOKUP_COUNT; q++) {
                int key = data.queryKey[q];
                Integer value = table.get(key);
                actualResult[q] = value == null ? -1 : value.intValue();
                baselineResult[q] = array.get(key);
            }
            BenchChecks.CheckResult check = BenchChecks.lookups(actualResult, baselineResult);

            final int[] keys = data.key;
            final int[] values = data.value;
            final int[] queries = data.queryKey;

            // Time only the 10,000 get calls on the structures built above.
            double actualLookupMs = medianMs(() -> {
                for (int i = 0; i < queries.length; i++) {
                    Integer value = table.get(queries[i]);
                    SINK += value == null ? -1 : value.intValue();
                }
            });
            double baselineLookupMs = medianMs(() -> {
                for (int i = 0; i < queries.length; i++) {
                    SINK += array.get(queries[i]);
                }
            });

            // Separately time building a fresh structure (construction + all puts).
            double actualBuildMs = medianMs(() -> {
                HashTable<Integer> fresh = new HashTable<>();
                for (int i = 0; i < keys.length; i++) {
                    fresh.put(keys[i], Integer.valueOf(values[i]));
                }
                SINK += fresh.size();
            });
            double baselineBuildMs = medianMs(() -> {
                BenchBaselines.LinearLookupArray fresh =
                        new BenchBaselines.LinearLookupArray(keys.length);
                for (int i = 0; i < keys.length; i++) {
                    fresh.put(keys[i], values[i]);
                }
                SINK += fresh.size;
            });

            System.out.printf("| %,d | %,d | %.3f | %.3f | %.2fx | %.3f | %.3f | %s | %.2f | %.2f |%n",
                    n, BenchData.LOOKUP_COUNT, baselineLookupMs, actualLookupMs,
                    speedup(baselineLookupMs, actualLookupMs),
                    baselineBuildMs, actualBuildMs, checkCell(check),
                    deltaMb(beforeBaseline, afterBaseline),
                    deltaMb(beforeActual, afterActual));
        }
    }
}
