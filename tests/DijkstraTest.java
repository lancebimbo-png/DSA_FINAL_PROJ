import java.util.Random;

public class DijkstraTest {

    private static final long NO_EDGE = Long.MAX_VALUE; // model marker for "no edge"

    // ---------------------------------------------------------------
    // Assertions and test runner.
    // ---------------------------------------------------------------
    @FunctionalInterface
    private interface Test {
        void run() throws Exception;
    }

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        run("unreachable vertices in disconnected graph", DijkstraTest::testUnreachableDisconnected);
        run("source with no edges", DijkstraTest::testSourceNoEdges);
        run("single-vertex graph", DijkstraTest::testSingleVertex);
        run("source out of range", DijkstraTest::testSourceOutOfRange);
        run("Result out-of-range queries", DijkstraTest::testResultOutOfRange);
        run("zero-weight edges", DijkstraTest::testZeroWeightEdges);
        run("zero-weight cycles", DijkstraTest::testZeroWeightCycles);
        run("multiple equal-length paths", DijkstraTest::testEqualLengthPaths);
        run("shorter path through longer first edge", DijkstraTest::testLongerFirstEdgeDecreaseKey);
        run("repeated decrease-key updates", DijkstraTest::testRepeatedDecreaseKey);
        run("pathTo validity contract", DijkstraTest::testPathToContract);
        run("long chain", DijkstraTest::testLongChain);
        run("distances beyond int range", DijkstraTest::testLongDistancesBeyondInt);
        run("star graph", DijkstraTest::testStar);
        run("complete graph with weighted edges", DijkstraTest::testCompleteGraphWeighted);
        run("complete graph with zero weights", DijkstraTest::testCompleteGraphZeroWeights);
        run("undirected all-sources symmetry", DijkstraTest::testUndirectedAllSources);
        run("updateWeight decreases edge to create shorter path", DijkstraTest::testUpdateWeightDecrease);
        run("updateWeight increases edge to force alternate route", DijkstraTest::testUpdateWeightIncrease);
        run("updateWeight sets edge to zero", DijkstraTest::testUpdateWeightToZero);
        run("updateWeight in unrelated component", DijkstraTest::testUpdateWeightUnrelated);
        run("removeEdge on chosen shortest path", DijkstraTest::testRemoveEdgeAlternatePath);
        run("removeEdge on non-shortest edge", DijkstraTest::testRemoveEdgeNonShortest);
        run("removeEdge disconnects a bridge", DijkstraTest::testRemoveEdgeBridge);
        run("repeated runs and graph non-mutation", DijkstraTest::testRepeatedRunsNonMutation);
        run("fuzz: static graphs vs O(V^2) model", DijkstraTest::testFuzzStaticAgainstModel);
        run("fuzz: dynamic graph updates vs O(V^2) model", DijkstraTest::testFuzzDynamicAgainstModel);

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void run(String name, Test test) {
        try {
            test.run();
            passed++;
            System.out.println("PASS " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("FAIL " + name + " - " + t);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void checkInt(int expected, int actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + ": expected " + expected + " but was " + actual);
        }
    }

    private static void checkLong(long expected, long actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + ": expected " + expected + " but was " + actual);
        }
    }

    private static void checkThrows(Class<? extends Throwable> type, Test action, String message) {
        try {
            action.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) {
                return;
            }
            throw new AssertionError(message + ": expected " + type.getSimpleName()
                    + " but got " + t.getClass().getSimpleName(), t);
        }
        throw new AssertionError(message + ": expected " + type.getSimpleName()
                + " but nothing was thrown");
    }

    // ---------------------------------------------------------------
    // Result and path validation helpers.
    // ---------------------------------------------------------------
    private static void checkResult(Graph g, int source, Dijkstra.Result r) {
        int n = g.vertexCount();
        check(r.dist.length == n, "dist length: expected " + n + " but was " + r.dist.length);
        check(r.prev.length == n, "prev length: expected " + n + " but was " + r.prev.length);
        checkLong(0L, r.dist[source], "dist[source]");
        checkInt(-1, r.prev[source], "prev[source]");

        for (int v = 0; v < n; v++) {
            boolean reachable = r.dist[v] != Dijkstra.INF;
            check(r.reachable(v) == reachable,
                    "reachable(" + v + "): expected " + reachable + " for dist " + r.dist[v]);

            if (!reachable) {
                checkLong(Dijkstra.INF, r.dist[v], "unreachable dist at " + v);
                checkInt(-1, r.prev[v], "unreachable prev at " + v);
                check(r.pathTo(v) == null, "unreachable pathTo should be null at " + v);
                continue;
            }

            int[] path = r.pathTo(v);
            check(path != null, "reachable pathTo should not be null at " + v);
            check(path.length >= 1 && path.length <= n,
                    "path length out of range at " + v + ": " + path.length);
            checkInt(source, path[0], "path start at " + v);
            checkInt(v, path[path.length - 1], "path end at " + v);

            boolean[] seen = new boolean[n];
            long sum = 0L;
            for (int i = 0; i < path.length; i++) {
                int x = path[i];
                check(x >= 0 && x < n, "path vertex out of range at " + v + ": " + x);
                check(!seen[x], "path repeats vertex " + x + " at target " + v);
                seen[x] = true;
                if (i > 0) {
                    int u = path[i - 1];
                    check(g.hasEdge(u, x), "path uses missing edge " + u + "-" + x
                            + " at target " + v);
                    int w = g.getWeight(u, x);
                    check(w >= 0, "path uses absent edge " + u + "-" + x + " at target " + v);
                    sum += w;
                }
            }
            checkLong(r.dist[v], sum, "path weight sum at target " + v);

            if (v == source) {
                check(path.length == 1, "source path should be exactly {source}");
            } else {
                check(path.length >= 2, "non-source path should have at least two vertices");
                int p = r.prev[v];
                check(p >= 0 && p < n, "prev out of range at " + v + ": " + p);
                checkInt(p, path[path.length - 2], "prev/path mismatch at " + v);
                check(g.hasEdge(p, v), "prev edge missing " + p + "-" + v);
                int w = g.getWeight(p, v);
                check(w >= 0, "prev edge absent " + p + "-" + v);
                check(r.dist[p] != Dijkstra.INF, "prev is unreachable at " + v);
                checkLong(r.dist[v], r.dist[p] + w, "prev relaxation mismatch at " + v);
            }
        }
    }

    private static void checkAllSources(Graph g) {
        for (int s = 0; s < g.vertexCount(); s++) {
            checkResult(g, s, Dijkstra.run(g, s));
        }
    }

    private static void checkArrayEquals(int[] expected, int[] actual, String message) {
        if (expected == null || actual == null) {
            check(expected == actual, message + ": one path is null");
            return;
        }
        check(expected.length == actual.length, message + ": length " + expected.length
                + " vs " + actual.length);
        for (int i = 0; i < expected.length; i++) {
            checkInt(expected[i], actual[i], message + " at " + i);
        }
    }

    private static void checkSameResult(Dijkstra.Result a, Dijkstra.Result b, String context) {
        check(a.dist.length == b.dist.length, context + ": dist length");
        for (int i = 0; i < a.dist.length; i++) {
            checkLong(a.dist[i], b.dist[i], context + ": dist[" + i + "]");
            checkInt(a.prev[i], b.prev[i], context + ": prev[" + i + "]");
            checkArrayEquals(a.pathTo(i), b.pathTo(i), context + ": pathTo(" + i + ")");
        }
    }

    private static boolean pathMatches(int[] path, int[]... candidates) {
        for (int[] candidate : candidates) {
            if (path.length != candidate.length) {
                continue;
            }
            boolean same = true;
            for (int i = 0; i < path.length; i++) {
                if (path[i] != candidate[i]) {
                    same = false;
                    break;
                }
            }
            if (same) {
                return true;
            }
        }
        return false;
    }

    private static int[][] snapshotWeights(Graph g) {
        int n = g.vertexCount();
        int[][] snapshot = new int[n][n];
        for (int u = 0; u < n; u++) {
            for (int v = 0; v < n; v++) {
                snapshot[u][v] = g.getWeight(u, v);
            }
        }
        return snapshot;
    }

    private static void checkWeightsUnchanged(Graph g, int[][] snapshot, String context) {
        for (int u = 0; u < snapshot.length; u++) {
            for (int v = 0; v < snapshot.length; v++) {
                checkInt(snapshot[u][v], g.getWeight(u, v),
                        context + ": weight " + u + "->" + v);
            }
        }
    }

    // ---------------------------------------------------------------
    // Model: O(V^2) array Dijkstra on a long adjacency matrix.
    // NO_EDGE (Long.MAX_VALUE) is checked before any addition.
    // ---------------------------------------------------------------
    private static long[] modelDijkstra(long[][] w, int source) {
        int n = w.length;
        long[] dist = new long[n];
        boolean[] used = new boolean[n];
        for (int i = 0; i < n; i++) {
            dist[i] = NO_EDGE;
        }
        dist[source] = 0L;

        for (int iter = 0; iter < n; iter++) {
            int u = -1;
            for (int v = 0; v < n; v++) {
                if (!used[v] && dist[v] != NO_EDGE && (u == -1 || dist[v] < dist[u])) {
                    u = v;
                }
            }
            if (u == -1) {
                break;
            }
            used[u] = true;
            for (int v = 0; v < n; v++) {
                if (w[u][v] != NO_EDGE && dist[u] != NO_EDGE) {
                    long candidate = dist[u] + w[u][v];
                    if (candidate < dist[v]) {
                        dist[v] = candidate;
                    }
                }
            }
        }
        return dist;
    }

    private static int modelEdgeCount(long[][] w) {
        int count = 0;
        for (int u = 0; u < w.length; u++) {
            for (int v = u + 1; v < w.length; v++) {
                if (w[u][v] != NO_EDGE) {
                    count++;
                }
            }
        }
        return count;
    }

    private static void checkAgainstModel(Graph g, int source, Dijkstra.Result r, long[][] model,
            String context) {
        int n = model.length;
        checkInt(n, g.vertexCount(), context + ": vertexCount");
        long[] expected = modelDijkstra(model, source);
        checkResult(g, source, r);
        for (int v = 0; v < n; v++) {
            boolean expectedReachable = expected[v] != NO_EDGE;
            check(r.reachable(v) == expectedReachable, context + ": reachable(" + v + ")");
            if (expectedReachable) {
                checkLong(expected[v], r.dist[v], context + ": dist[" + v + "]");
            } else {
                checkLong(Dijkstra.INF, r.dist[v], context + ": unreachable dist[" + v + "]");
            }
        }
    }

    private static int randomWeight(Random rnd) {
        int r = rnd.nextInt(100);
        if (r < 20) {
            return 0;
        }
        if (r < 45) {
            return 1 + rnd.nextInt(9);
        }
        if (r < 65) {
            return 1 + rnd.nextInt(1000);
        }
        if (r < 80) {
            return Integer.MAX_VALUE;
        }
        return rnd.nextInt(Integer.MAX_VALUE);
    }

    // ---------------------------------------------------------------
    // Tests.
    // ---------------------------------------------------------------
    private static void testUnreachableDisconnected() throws Exception {
        Graph g = new Graph(5);
        g.addEdge(0, 1, 4);
        g.addEdge(2, 3, 6);

        Dijkstra.Result r0 = Dijkstra.run(g, 0);
        checkResult(g, 0, r0);
        checkLong(0L, r0.dist[0], "source distance");
        checkLong(4L, r0.dist[1], "reachable vertex distance");
        checkLong(Dijkstra.INF, r0.dist[2], "unreachable vertex 2");
        checkLong(Dijkstra.INF, r0.dist[3], "unreachable vertex 3");
        checkLong(Dijkstra.INF, r0.dist[4], "unreachable vertex 4");
        check(!r0.reachable(2) && !r0.reachable(3) && !r0.reachable(4), "reachable flags");
        check(r0.pathTo(2) == null && r0.pathTo(3) == null && r0.pathTo(4) == null,
                "unreachable paths");
        checkInt(-1, r0.prev[2], "unreachable prev 2");
        checkInt(-1, r0.prev[3], "unreachable prev 3");
        checkInt(-1, r0.prev[4], "unreachable prev 4");

        Dijkstra.Result r2 = Dijkstra.run(g, 2);
        checkResult(g, 2, r2);
        checkLong(0L, r2.dist[2], "source 2 distance");
        checkLong(6L, r2.dist[3], "reachable vertex 3 distance");
        checkLong(Dijkstra.INF, r2.dist[0], "unreachable vertex 0 from source 2");
        checkLong(Dijkstra.INF, r2.dist[1], "unreachable vertex 1 from source 2");
        checkLong(Dijkstra.INF, r2.dist[4], "unreachable vertex 4 from source 2");
    }

    private static void testSourceNoEdges() throws Exception {
        Graph g = new Graph(4);
        Dijkstra.Result r = Dijkstra.run(g, 2);
        checkResult(g, 2, r);
        checkLong(0L, r.dist[2], "source distance");
        checkInt(-1, r.prev[2], "source prev");
        check(r.reachable(2), "source should be reachable");
        int[] path = r.pathTo(2);
        check(path != null && path.length == 1 && path[0] == 2, "source path should be {2}");
        for (int v = 0; v < 4; v++) {
            if (v == 2) {
                continue;
            }
            checkLong(Dijkstra.INF, r.dist[v], "isolated vertex dist " + v);
            check(!r.reachable(v), "isolated vertex reachable flag " + v);
            check(r.pathTo(v) == null, "isolated vertex path " + v);
            checkInt(-1, r.prev[v], "isolated vertex prev " + v);
        }
    }

    private static void testSingleVertex() throws Exception {
        Graph g = new Graph(1);
        Dijkstra.Result r = Dijkstra.run(g, 0);
        checkResult(g, 0, r);
        checkLong(0L, r.dist[0], "single vertex distance");
        checkInt(-1, r.prev[0], "single vertex prev");
        check(r.reachable(0), "single vertex should be reachable");
        int[] path = r.pathTo(0);
        check(path != null && path.length == 1 && path[0] == 0, "single vertex path");
    }

    private static void testSourceOutOfRange() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        g.addEdge(1, 2, 6);
        int[][] before = snapshotWeights(g);
        int edgesBefore = g.edgeCount();

        checkThrows(IllegalArgumentException.class, () -> Dijkstra.run(g, -1), "source -1");
        checkThrows(IllegalArgumentException.class, () -> Dijkstra.run(g, 3), "source n");
        checkThrows(IllegalArgumentException.class, () -> Dijkstra.run(g, Integer.MIN_VALUE),
                "source MIN_VALUE");
        checkThrows(IllegalArgumentException.class, () -> Dijkstra.run(g, Integer.MAX_VALUE),
                "source MAX_VALUE");
        checkInt(edgesBefore, g.edgeCount(), "edgeCount after invalid sources");
        checkWeightsUnchanged(g, before, "after invalid sources");

        Graph empty = new Graph(0);
        checkThrows(IllegalArgumentException.class, () -> Dijkstra.run(empty, 0),
                "source 0 on empty graph");
        checkThrows(IllegalArgumentException.class, () -> Dijkstra.run(empty, -1),
                "source -1 on empty graph");
        checkThrows(IllegalArgumentException.class, () -> Dijkstra.run(empty, 1),
                "source 1 on empty graph");
    }

    private static void testResultOutOfRange() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 2);
        Dijkstra.Result r = Dijkstra.run(g, 0);

        checkThrows(IllegalArgumentException.class, () -> r.reachable(-1), "reachable(-1)");
        checkThrows(IllegalArgumentException.class, () -> r.reachable(3), "reachable(n)");
        checkThrows(IllegalArgumentException.class, () -> r.pathTo(-1), "pathTo(-1)");
        checkThrows(IllegalArgumentException.class, () -> r.pathTo(3), "pathTo(n)");
    }

    private static void testZeroWeightEdges() throws Exception {
        Graph g = new Graph(6);
        g.addEdge(0, 1, 0);
        g.addEdge(1, 2, 0);
        g.addEdge(2, 3, 5);
        g.addEdge(0, 4, 0);

        Dijkstra.Result r = Dijkstra.run(g, 0);
        checkResult(g, 0, r);
        checkLong(0L, r.dist[0], "dist 0");
        checkLong(0L, r.dist[1], "dist 1 via zero edge");
        checkLong(0L, r.dist[2], "dist 2 via zero edges");
        checkLong(5L, r.dist[3], "dist 3");
        checkLong(0L, r.dist[4], "dist 4 via zero edge");
        checkLong(Dijkstra.INF, r.dist[5], "isolated vertex dist");
        int[] p2 = r.pathTo(2);
        check(p2 != null && p2[0] == 0 && p2[p2.length - 1] == 2, "zero-weight path endpoints");
        check(r.reachable(2), "zero-weight vertex reachable");
    }

    private static void testZeroWeightCycles() throws Exception {
        Graph g = new Graph(6);
        g.addEdge(0, 1, 0);
        g.addEdge(1, 2, 0);
        g.addEdge(2, 0, 0);
        g.addEdge(2, 3, 7);

        Dijkstra.Result r = Dijkstra.run(g, 0);
        checkResult(g, 0, r);
        checkLong(0L, r.dist[0], "zero-cycle dist 0");
        checkLong(0L, r.dist[1], "zero-cycle dist 1");
        checkLong(0L, r.dist[2], "zero-cycle dist 2");
        checkLong(7L, r.dist[3], "zero-cycle exit dist");
        checkLong(Dijkstra.INF, r.dist[4], "zero-cycle isolated vertex 4");
        checkLong(Dijkstra.INF, r.dist[5], "zero-cycle isolated vertex 5");
        check(r.reachable(1) && r.reachable(2), "zero-cycle vertices reachable");

        Graph h = new Graph(6);
        h.addEdge(0, 1, 3);
        h.addEdge(1, 2, 0);
        h.addEdge(2, 3, 0);
        h.addEdge(3, 1, 0);
        h.addEdge(4, 5, 1);

        Dijkstra.Result rh = Dijkstra.run(h, 0);
        checkResult(h, 0, rh);
        checkLong(3L, rh.dist[1], "attached zero-cycle dist 1");
        checkLong(3L, rh.dist[2], "attached zero-cycle dist 2");
        checkLong(3L, rh.dist[3], "attached zero-cycle dist 3");
        checkLong(Dijkstra.INF, rh.dist[4], "other component dist 4");
        checkLong(Dijkstra.INF, rh.dist[5], "other component dist 5");
    }

    private static void testEqualLengthPaths() throws Exception {
        Graph g = new Graph(4);
        g.addEdge(0, 1, 1);
        g.addEdge(1, 3, 2);
        g.addEdge(0, 2, 1);
        g.addEdge(2, 3, 2);
        g.addEdge(0, 3, 3);

        Dijkstra.Result r = Dijkstra.run(g, 0);
        checkResult(g, 0, r);
        checkLong(1L, r.dist[1], "equal-path dist 1");
        checkLong(1L, r.dist[2], "equal-path dist 2");
        checkLong(3L, r.dist[3], "equal-path dist 3");
        int[] p = r.pathTo(3);
        check(pathMatches(p, new int[] {0, 3}, new int[] {0, 1, 3}, new int[] {0, 2, 3}),
                "equal-length path is not one of the shortest paths");
        check(r.reachable(3), "equal-path target reachable");

        Dijkstra.Result again = Dijkstra.run(g, 0);
        checkSameResult(r, again, "equal-path deterministic rerun");
    }

    private static void testLongerFirstEdgeDecreaseKey() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 10);
        g.addEdge(0, 2, 1);
        g.addEdge(2, 1, 1);

        Dijkstra.Result r = Dijkstra.run(g, 0);
        checkResult(g, 0, r);
        checkLong(2L, r.dist[1], "decrease-key dist 1");
        checkInt(2, r.prev[1], "decrease-key prev 1");
        checkArrayEquals(new int[] {0, 2, 1}, r.pathTo(1), "decrease-key path 1");
        checkLong(1L, r.dist[2], "decrease-key dist 2");
        checkArrayEquals(new int[] {0, 2}, r.pathTo(2), "decrease-key path 2");
    }

    private static void testRepeatedDecreaseKey() throws Exception {
        Graph g = new Graph(5);
        g.addEdge(0, 4, 100); // X = 4
        g.addEdge(0, 1, 1);   // A = 1
        g.addEdge(1, 4, 50);
        g.addEdge(0, 2, 2);   // B = 2
        g.addEdge(2, 4, 4);
        g.addEdge(0, 3, 3);   // C = 3
        g.addEdge(3, 4, 1);

        Dijkstra.Result r = Dijkstra.run(g, 0);
        checkResult(g, 0, r);
        checkLong(1L, r.dist[1], "repeated decrease dist A");
        checkLong(2L, r.dist[2], "repeated decrease dist B");
        checkLong(3L, r.dist[3], "repeated decrease dist C");
        checkLong(4L, r.dist[4], "repeated decrease dist X");
        checkInt(3, r.prev[4], "repeated decrease prev X");
        checkArrayEquals(new int[] {0, 3, 4}, r.pathTo(4), "repeated decrease path X");
    }

    private static void testPathToContract() throws Exception {
        Graph g = new Graph(7);
        g.addEdge(0, 1, 2);
        g.addEdge(1, 2, 3);
        g.addEdge(0, 3, 0);
        g.addEdge(3, 2, 1);
        g.addEdge(2, 4, 0);
        g.addEdge(4, 2, 0);
        g.addEdge(1, 5, 100);
        // vertex 6 is isolated

        checkAllSources(g);

        Dijkstra.Result r = Dijkstra.run(g, 0);
        checkResult(g, 0, r);
        int[] p = r.pathTo(4);
        check(p != null, "contract path should exist");
        check(p[0] == 0 && p[p.length - 1] == 4, "contract path endpoints");
        check(r.pathTo(6) == null, "contract isolated path is null");
        checkArrayEquals(r.pathTo(4), r.pathTo(4), "pathTo repeated call");
    }

    private static void testLongChain() throws Exception {
        int chainVertices = 2001; // 0..1999 chain, 2000 isolated
        Graph g = new Graph(chainVertices);
        long[] prefix = new long[chainVertices];
        for (int i = 0; i + 1 < chainVertices - 1; i++) {
            int w = (i % 7) + 1;
            g.addEdge(i, i + 1, w);
            prefix[i + 1] = prefix[i] + w;
        }

        Dijkstra.Result r0 = Dijkstra.run(g, 0);
        checkResult(g, 0, r0);
        for (int i = 0; i < chainVertices - 1; i++) {
            checkLong(prefix[i], r0.dist[i], "long chain dist " + i);
            if (i > 0) {
                checkInt(i - 1, r0.prev[i], "long chain prev " + i);
            }
        }
        checkLong(Dijkstra.INF, r0.dist[chainVertices - 1], "long chain isolated vertex");
        int[] p = r0.pathTo(1999);
        check(p != null && p.length == 2000, "long chain path length");
        check(p[0] == 0 && p[p.length - 1] == 1999, "long chain path endpoints");

        Dijkstra.Result rLast = Dijkstra.run(g, 1999);
        checkResult(g, 1999, rLast);
        for (int i = 0; i < chainVertices - 1; i++) {
            checkLong(prefix[1999] - prefix[i], rLast.dist[i], "reverse chain dist " + i);
            if (i < 1999) {
                checkInt(i + 1, rLast.prev[i], "reverse chain prev " + i);
            }
        }
        checkLong(Dijkstra.INF, rLast.dist[chainVertices - 1], "reverse chain isolated vertex");
    }

    private static void testLongDistancesBeyondInt() throws Exception {
        Graph g = new Graph(5);
        for (int i = 0; i < 4; i++) {
            g.addEdge(i, i + 1, Integer.MAX_VALUE);
        }

        Dijkstra.Result r = Dijkstra.run(g, 0);
        checkResult(g, 0, r);
        for (int i = 0; i < 5; i++) {
            checkLong((long) i * Integer.MAX_VALUE, r.dist[i], "long distance at " + i);
            if (i > 0) {
                checkInt(i - 1, r.prev[i], "long distance prev " + i);
            }
        }
        checkArrayEquals(new int[] {0, 1, 2, 3, 4}, r.pathTo(4), "long distance path");
    }

    private static void testStar() throws Exception {
        int leaves = 40;
        Graph g = new Graph(leaves + 1);
        int[] w = new int[leaves + 1];
        for (int i = 1; i <= leaves; i++) {
            w[i] = i % 9;
            g.addEdge(0, i, w[i]);
        }

        Dijkstra.Result center = Dijkstra.run(g, 0);
        checkResult(g, 0, center);
        checkLong(0L, center.dist[0], "star center dist");
        for (int i = 1; i <= leaves; i++) {
            checkLong(w[i], center.dist[i], "star leaf dist " + i);
            checkInt(0, center.prev[i], "star leaf prev " + i);
            checkArrayEquals(new int[] {0, i}, center.pathTo(i), "star leaf path " + i);
        }

        Dijkstra.Result leaf = Dijkstra.run(g, 1);
        checkResult(g, 1, leaf);
        checkLong(0L, leaf.dist[1], "star source leaf dist");
        checkLong(w[1], leaf.dist[0], "star center from leaf dist");
        checkInt(1, leaf.prev[0], "star center prev from leaf");
        for (int i = 2; i <= leaves; i++) {
            checkLong((long) w[1] + w[i], leaf.dist[i], "star leaf-to-leaf dist " + i);
            checkInt(0, leaf.prev[i], "star leaf-to-leaf prev " + i);
            checkArrayEquals(new int[] {1, 0, i}, leaf.pathTo(i), "star leaf-to-leaf path " + i);
        }
    }

    private static void testCompleteGraphWeighted() throws Exception {
        int n = 10;
        Graph g = new Graph(n);
        long[][] model = new long[n][n];
        for (int u = 0; u < n; u++) {
            for (int v = 0; v < n; v++) {
                model[u][v] = NO_EDGE;
            }
        }
        for (int u = 0; u < n; u++) {
            for (int v = u + 1; v < n; v++) {
                int weight = (u == 0 || v == 0) ? 1 : 100;
                g.addEdge(u, v, weight);
                model[u][v] = weight;
                model[v][u] = weight;
            }
        }

        for (int s = 0; s < n; s++) {
            Dijkstra.Result r = Dijkstra.run(g, s);
            checkAgainstModel(g, s, r, model, "complete weighted source " + s);
        }

        Dijkstra.Result r1 = Dijkstra.run(g, 1);
        checkLong(2L, r1.dist[2], "complete graph indirect distance");
        checkArrayEquals(new int[] {1, 0, 2}, r1.pathTo(2), "complete graph indirect path");
    }

    private static void testCompleteGraphZeroWeights() throws Exception {
        int n = 10;
        Graph g = new Graph(n);
        long[][] model = new long[n][n];
        for (int u = 0; u < n; u++) {
            for (int v = 0; v < n; v++) {
                model[u][v] = NO_EDGE;
            }
        }
        for (int u = 0; u < n; u++) {
            for (int v = u + 1; v < n; v++) {
                g.addEdge(u, v, 0);
                model[u][v] = 0;
                model[v][u] = 0;
            }
        }

        for (int s = 0; s < n; s++) {
            Dijkstra.Result r = Dijkstra.run(g, s);
            checkAgainstModel(g, s, r, model, "complete zero source " + s);
            for (int v = 0; v < n; v++) {
                checkLong(0L, r.dist[v], "complete zero dist " + s + "->" + v);
                check(r.reachable(v), "complete zero reachable " + s + "->" + v);
            }
        }
    }

    private static void testUndirectedAllSources() throws Exception {
        int n = 8;
        Graph g = new Graph(n);
        g.addEdge(0, 1, 2);
        g.addEdge(1, 2, 0);
        g.addEdge(2, 3, 5);
        g.addEdge(3, 0, 1);
        g.addEdge(0, 4, 7);
        g.addEdge(4, 5, 0);
        g.addEdge(5, 6, 3);
        // vertex 7 is isolated

        Dijkstra.Result[] results = new Dijkstra.Result[n];
        for (int s = 0; s < n; s++) {
            results[s] = Dijkstra.run(g, s);
            checkResult(g, s, results[s]);
        }
        for (int u = 0; u < n; u++) {
            for (int v = 0; v < n; v++) {
                checkLong(results[u].dist[v], results[v].dist[u],
                        "undirected symmetry " + u + "-" + v);
                check(results[u].reachable(v) == results[v].reachable(u),
                        "undirected reachability " + u + "-" + v);
            }
        }
    }

    private static Graph updateGraph() {
        Graph g = new Graph(5);
        g.addEdge(0, 1, 5);
        g.addEdge(1, 4, 5);
        g.addEdge(0, 2, 2);
        g.addEdge(2, 3, 2);
        g.addEdge(3, 4, 20);
        g.addEdge(0, 4, 50);
        return g;
    }

    private static void testUpdateWeightDecrease() throws Exception {
        Graph g = updateGraph();
        Dijkstra.Result before = Dijkstra.run(g, 0);
        checkResult(g, 0, before);
        checkLong(10L, before.dist[4], "before update dist 4");
        checkInt(1, before.prev[4], "before update prev 4");
        checkArrayEquals(new int[] {0, 1, 4}, before.pathTo(4), "before update path 4");

        check(g.updateWeight(4, 3, 1), "reversed updateWeight should succeed");
        Dijkstra.Result after = Dijkstra.run(g, 0);
        checkResult(g, 0, after);
        checkLong(5L, after.dist[4], "after decrease dist 4");
        checkInt(3, after.prev[4], "after decrease prev 4");
        checkArrayEquals(new int[] {0, 2, 3, 4}, after.pathTo(4), "after decrease path 4");
        checkLong(5L, after.dist[1], "after decrease dist 1");
        checkLong(2L, after.dist[2], "after decrease dist 2");
        checkLong(4L, after.dist[3], "after decrease dist 3");
    }

    private static void testUpdateWeightIncrease() throws Exception {
        Graph g = updateGraph();
        Dijkstra.Result before = Dijkstra.run(g, 0);
        checkResult(g, 0, before);
        checkLong(10L, before.dist[4], "before increase dist 4");
        checkArrayEquals(new int[] {0, 1, 4}, before.pathTo(4), "before increase path 4");

        check(g.updateWeight(1, 4, 30), "increase updateWeight should succeed");
        Dijkstra.Result after = Dijkstra.run(g, 0);
        checkResult(g, 0, after);
        checkLong(24L, after.dist[4], "after increase dist 4");
        checkInt(3, after.prev[4], "after increase prev 4");
        checkArrayEquals(new int[] {0, 2, 3, 4}, after.pathTo(4), "after increase path 4");
        checkLong(5L, after.dist[1], "after increase dist 1");
    }

    private static void testUpdateWeightToZero() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 9);
        g.addEdge(0, 2, 4);
        g.addEdge(2, 1, 4);

        Dijkstra.Result before = Dijkstra.run(g, 0);
        checkResult(g, 0, before);
        checkLong(8L, before.dist[1], "before zero update dist 1");
        checkInt(2, before.prev[1], "before zero update prev 1");

        check(g.updateWeight(0, 1, 0), "update to zero should succeed");
        Dijkstra.Result after = Dijkstra.run(g, 0);
        checkResult(g, 0, after);
        checkLong(0L, after.dist[1], "after zero update dist 1");
        checkInt(0, after.prev[1], "after zero update prev 1");
        checkArrayEquals(new int[] {0, 1}, after.pathTo(1), "after zero update path 1");
        checkLong(4L, after.dist[2], "after zero update dist 2");
    }

    private static void testUpdateWeightUnrelated() throws Exception {
        Graph g = new Graph(6);
        g.addEdge(0, 1, 3);
        g.addEdge(1, 2, 4);
        g.addEdge(3, 4, 7);
        g.addEdge(4, 5, 1);

        Dijkstra.Result before = Dijkstra.run(g, 0);
        checkResult(g, 0, before);
        checkLong(0L, before.dist[0], "unrelated before dist 0");
        checkLong(3L, before.dist[1], "unrelated before dist 1");
        checkLong(7L, before.dist[2], "unrelated before dist 2");
        checkLong(Dijkstra.INF, before.dist[3], "unrelated before dist 3");
        checkLong(Dijkstra.INF, before.dist[4], "unrelated before dist 4");
        checkLong(Dijkstra.INF, before.dist[5], "unrelated before dist 5");

        check(g.updateWeight(4, 3, 2), "unrelated reversed update should succeed");
        Dijkstra.Result after = Dijkstra.run(g, 0);
        checkResult(g, 0, after);
        checkLong(0L, after.dist[0], "unrelated after dist 0");
        checkLong(3L, after.dist[1], "unrelated after dist 1");
        checkLong(7L, after.dist[2], "unrelated after dist 2");
        checkLong(Dijkstra.INF, after.dist[3], "unrelated after dist 3");
        checkLong(Dijkstra.INF, after.dist[4], "unrelated after dist 4");
        checkLong(Dijkstra.INF, after.dist[5], "unrelated after dist 5");

        Dijkstra.Result other = Dijkstra.run(g, 3);
        checkResult(g, 3, other);
        checkLong(0L, other.dist[3], "unrelated other dist 3");
        checkLong(2L, other.dist[4], "unrelated other dist 4");
        checkLong(3L, other.dist[5], "unrelated other dist 5");
    }

    private static Graph alternatePathGraph() {
        Graph g = new Graph(4);
        g.addEdge(0, 1, 1);
        g.addEdge(1, 3, 2);
        g.addEdge(0, 2, 2);
        g.addEdge(2, 3, 2);
        return g;
    }

    private static void testRemoveEdgeAlternatePath() throws Exception {
        Graph g = alternatePathGraph();
        Dijkstra.Result before = Dijkstra.run(g, 0);
        checkResult(g, 0, before);
        checkLong(3L, before.dist[3], "before remove dist 3");
        checkArrayEquals(new int[] {0, 1, 3}, before.pathTo(3), "before remove path 3");

        check(g.removeEdge(1, 3), "remove shortest-path edge should succeed");
        Dijkstra.Result after = Dijkstra.run(g, 0);
        checkResult(g, 0, after);
        checkLong(4L, after.dist[3], "after remove dist 3");
        checkArrayEquals(new int[] {0, 2, 3}, after.pathTo(3), "after remove path 3");
        checkLong(1L, after.dist[1], "after remove dist 1");
        checkLong(2L, after.dist[2], "after remove dist 2");
        check(!g.hasEdge(1, 3) && !g.hasEdge(3, 1), "removed edge should be absent");
    }

    private static void testRemoveEdgeNonShortest() throws Exception {
        Graph g = alternatePathGraph();
        Dijkstra.Result before = Dijkstra.run(g, 0);
        checkResult(g, 0, before);
        checkLong(3L, before.dist[3], "non-shortest before dist 3");

        check(g.removeEdge(0, 2), "remove non-shortest edge should succeed");
        Dijkstra.Result after = Dijkstra.run(g, 0);
        checkResult(g, 0, after);
        checkLong(3L, after.dist[3], "non-shortest after dist 3");
        checkArrayEquals(new int[] {0, 1, 3}, after.pathTo(3), "non-shortest after path 3");
        checkLong(5L, after.dist[2], "non-shortest after dist 2");
        check(!g.hasEdge(0, 2) && !g.hasEdge(2, 0), "removed edge should be absent");
    }

    private static void testRemoveEdgeBridge() throws Exception {
        Graph g = new Graph(4);
        g.addEdge(0, 1, 4);
        g.addEdge(1, 2, 1);
        g.addEdge(2, 3, 2);

        Dijkstra.Result before = Dijkstra.run(g, 0);
        checkResult(g, 0, before);
        checkLong(7L, before.dist[3], "bridge before dist 3");

        check(g.removeEdge(1, 2), "remove bridge should succeed");
        Dijkstra.Result r0 = Dijkstra.run(g, 0);
        checkResult(g, 0, r0);
        checkLong(0L, r0.dist[0], "bridge source 0 dist");
        checkLong(4L, r0.dist[1], "bridge reachable dist 1");
        checkLong(Dijkstra.INF, r0.dist[2], "bridge unreachable dist 2 from 0");
        checkLong(Dijkstra.INF, r0.dist[3], "bridge unreachable dist 3 from 0");
        check(!r0.reachable(2) && !r0.reachable(3), "bridge unreachable flags from 0");
        check(r0.pathTo(2) == null && r0.pathTo(3) == null, "bridge unreachable paths from 0");
        checkInt(-1, r0.prev[2], "bridge prev 2 from 0");
        checkInt(-1, r0.prev[3], "bridge prev 3 from 0");

        Dijkstra.Result r2 = Dijkstra.run(g, 2);
        checkResult(g, 2, r2);
        checkLong(0L, r2.dist[2], "bridge source 2 dist");
        checkLong(2L, r2.dist[3], "bridge reachable dist 3 from 2");
        checkLong(Dijkstra.INF, r2.dist[0], "bridge unreachable dist 0 from 2");
        checkLong(Dijkstra.INF, r2.dist[1], "bridge unreachable dist 1 from 2");
        check(r2.pathTo(0) == null && r2.pathTo(1) == null, "bridge unreachable paths from 2");
    }

    private static void testRepeatedRunsNonMutation() throws Exception {
        Graph g = new Graph(7);
        g.addEdge(0, 1, 2);
        g.addEdge(1, 2, 1);
        g.addEdge(2, 0, 2);
        g.addEdge(2, 3, 0);
        g.addEdge(3, 4, 4);
        g.addEdge(4, 5, 1);
        g.addEdge(5, 3, 1);
        // vertex 6 is isolated

        int[][] beforeWeights = snapshotWeights(g);
        int edgesBefore = g.edgeCount();
        Dijkstra.Result[] first = new Dijkstra.Result[g.vertexCount()];
        for (int s = 0; s < g.vertexCount(); s++) {
            first[s] = Dijkstra.run(g, s);
            checkResult(g, s, first[s]);
        }

        for (int s = 0; s < g.vertexCount(); s++) {
            Dijkstra.Result again = Dijkstra.run(g, s);
            checkResult(g, s, again);
            checkSameResult(first[s], again, "rerun source " + s);
        }

        checkInt(edgesBefore, g.edgeCount(), "edgeCount after repeated runs");
        checkWeightsUnchanged(g, beforeWeights, "after repeated runs");
    }

    // ---------------------------------------------------------------
    // Fuzz tests.
    // ---------------------------------------------------------------
    private static void testFuzzStaticAgainstModel() throws Exception {
        int[] sizes = {0, 1, 2, 3, 5, 8, 12, 20};
        for (int si = 0; si < sizes.length; si++) {
            for (int seedIndex = 0; seedIndex < 8; seedIndex++) {
                int n = sizes[si];
                int seed = 7000 + si * 101 + seedIndex;
                Random rnd = new Random(seed);
                Graph g = new Graph(n);
                long[][] model = new long[n][n];
                for (int u = 0; u < n; u++) {
                    for (int v = 0; v < n; v++) {
                        model[u][v] = NO_EDGE;
                    }
                }

                for (int u = 0; u < n; u++) {
                    for (int v = u + 1; v < n; v++) {
                        if (rnd.nextInt(100) < 35) {
                            int weight = randomWeight(rnd);
                            check(g.addEdge(u, v, weight),
                                    "static fuzz add failed at seed " + seed);
                            model[u][v] = weight;
                            model[v][u] = weight;
                        }
                    }
                }
                checkInt(modelEdgeCount(model), g.edgeCount(),
                        "static fuzz edgeCount at seed " + seed);

                if (n == 0) {
                    checkThrows(IllegalArgumentException.class, () -> Dijkstra.run(g, 0),
                            "static fuzz empty source 0 at seed " + seed);
                    checkThrows(IllegalArgumentException.class, () -> Dijkstra.run(g, -1),
                            "static fuzz empty source -1 at seed " + seed);
                    continue;
                }

                for (int s = 0; s < n; s++) {
                    Dijkstra.Result r = Dijkstra.run(g, s);
                    checkAgainstModel(g, s, r, model,
                            "static fuzz seed " + seed + " n " + n + " source " + s);
                }
            }
        }
    }

    private static void testFuzzDynamicAgainstModel() throws Exception {
        int[] sizes = {2, 3, 5, 8, 12};
        for (int si = 0; si < sizes.length; si++) {
            for (int seedIndex = 0; seedIndex < 6; seedIndex++) {
                int n = sizes[si];
                int seed = 9000 + si * 131 + seedIndex;
                Random rnd = new Random(seed);
                Graph g = new Graph(n);
                long[][] model = new long[n][n];
                for (int u = 0; u < n; u++) {
                    for (int v = 0; v < n; v++) {
                        model[u][v] = NO_EDGE;
                    }
                }

                for (int u = 0; u < n; u++) {
                    for (int v = u + 1; v < n; v++) {
                        if (rnd.nextInt(100) < 30) {
                            int weight = randomWeight(rnd);
                            check(g.addEdge(u, v, weight),
                                    "dynamic fuzz initial add failed at seed " + seed);
                            model[u][v] = weight;
                            model[v][u] = weight;
                        }
                    }
                }

                for (int step = 0; step < 200; step++) {
                    int op = rnd.nextInt(100);
                    String context = "dynamic fuzz seed " + seed + " n " + n + " step " + step;

                    if (op < 40) {
                        int u = rnd.nextInt(n);
                        int v = rnd.nextInt(n);
                        while (v == u) {
                            v = rnd.nextInt(n);
                        }
                        int weight = randomWeight(rnd);
                        boolean expected = model[u][v] == NO_EDGE;
                        boolean actual = g.addEdge(u, v, weight);
                        check(actual == expected, context + ": addEdge expected "
                                + expected + " but was " + actual);
                        if (expected) {
                            model[u][v] = weight;
                            model[v][u] = weight;
                        }
                    } else if (op < 75) {
                        int u = rnd.nextInt(n);
                        int v = rnd.nextInt(n);
                        int weight = randomWeight(rnd);
                        boolean expected = model[u][v] != NO_EDGE;
                        boolean actual = g.updateWeight(u, v, weight);
                        check(actual == expected, context + ": updateWeight expected "
                                + expected + " but was " + actual);
                        if (expected) {
                            model[u][v] = weight;
                            model[v][u] = weight;
                        }
                    } else {
                        int u = rnd.nextInt(n);
                        int v = rnd.nextInt(n);
                        boolean expected = model[u][v] != NO_EDGE;
                        boolean actual = g.removeEdge(u, v);
                        check(actual == expected, context + ": removeEdge expected "
                                + expected + " but was " + actual);
                        if (expected) {
                            model[u][v] = NO_EDGE;
                            model[v][u] = NO_EDGE;
                        }
                    }

                    checkInt(modelEdgeCount(model), g.edgeCount(), context + ": edgeCount");
                    for (int s = 0; s < n; s++) {
                        Dijkstra.Result r = Dijkstra.run(g, s);
                        checkAgainstModel(g, s, r, model, context + " source " + s);
                    }
                }
            }
        }
    }
}
