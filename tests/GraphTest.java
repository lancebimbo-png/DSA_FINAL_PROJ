import java.util.Random;

public class GraphTest {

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
        run("constructor edge cases", GraphTest::testConstructorEdges);
        run("add edge basic", GraphTest::testAddEdgeBasic);
        run("duplicate add same weight", GraphTest::testAddDuplicateSameWeight);
        run("duplicate add different weight", GraphTest::testAddDuplicateDifferentWeight);
        run("duplicate add reversed arguments", GraphTest::testAddDuplicateReversed);
        run("duplicate add with negative weight throws", GraphTest::testAddDuplicateNegativeThrows);
        run("negative weights rejected in addEdge", GraphTest::testAddNegativeWeights);
        run("self-loop rejected in addEdge", GraphTest::testAddSelfLoop);
        run("out-of-range rejected in addEdge", GraphTest::testAddOutOfRange);
        run("zero weight allowed", GraphTest::testZeroWeightAllowed);
        run("max weight accepted", GraphTest::testMaxWeight);
        run("update changes both directions", GraphTest::testUpdateBothDirections);
        run("update reversed arguments", GraphTest::testUpdateReversedArguments);
        run("update to zero weight", GraphTest::testUpdateToZero);
        run("negative weight rejected in updateWeight", GraphTest::testUpdateNegativeWeight);
        run("update absent edge returns false", GraphTest::testUpdateAbsentEdge);
        run("update absent edge with negative weight throws", GraphTest::testUpdateAbsentNegativeThrows);
        run("update self-loop behavior", GraphTest::testUpdateSelfLoop);
        run("out-of-range rejected in updateWeight", GraphTest::testUpdateOutOfRange);
        run("update leaves other same-weight edges alone", GraphTest::testUpdateIsolatesTarget);
        run("remove edge both directions", GraphTest::testRemoveBasic);
        run("remove with reversed arguments", GraphTest::testRemoveReversed);
        run("remove twice and missing edge", GraphTest::testRemoveTwiceAndMissing);
        run("remove missing edge leaves same-weight edge", GraphTest::testRemoveMissingSameWeight);
        run("remove self-loop returns false", GraphTest::testRemoveSelfLoop);
        run("out-of-range rejected in removeEdge", GraphTest::testRemoveOutOfRange);
        run("remove head of adjacency list", GraphTest::testRemoveHead);
        run("remove middle of adjacency list", GraphTest::testRemoveMiddle);
        run("remove tail of adjacency list", GraphTest::testRemoveTail);
        run("remove counterpart head/middle/tail and last neighbor", GraphTest::testRemoveCounterpartPositions);
        run("duplicate adds leave one node", GraphTest::testDuplicateAddsLeaveSingleNode);
        run("getWeight on absent edges", GraphTest::testGetWeightAbsent);
        run("hasEdge on absent edges", GraphTest::testHasEdgeAbsent);
        run("edgeCount consistency", GraphTest::testEdgeCountConsistency);
        run("adjacency list invariants after every operation", GraphTest::testAdjacencyInvariants);
        run("fuzz against adjacency matrix model", GraphTest::testFuzzAgainstMatrixModel);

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
    // Helpers for checking graph edges, list order, and invariants.
    // ---------------------------------------------------------------
    private static void checkEdge(Graph g, int u, int v, int w) {
        check(g.hasEdge(u, v), "expected edge " + u + "-" + v);
        check(g.hasEdge(v, u), "expected reverse edge " + v + "-" + u);
        checkInt(w, g.getWeight(u, v), "weight " + u + "->" + v);
        checkInt(w, g.getWeight(v, u), "weight " + v + "->" + u);
    }

    private static void checkAbsent(Graph g, int u, int v) {
        check(!g.hasEdge(u, v), "expected no edge " + u + "-" + v);
        check(!g.hasEdge(v, u), "expected no reverse edge " + v + "-" + u);
        checkInt(-1, g.getWeight(u, v), "expected no weight " + u + "->" + v);
        checkInt(-1, g.getWeight(v, u), "expected no weight " + v + "->" + u);
    }

    // Walks a vertex's adjacency list and returns the neighbor IDs in order.
    private static int[] neighbors(Graph g, int u) {
        int n = g.vertexCount();
        int[] buf = new int[n];
        int count = 0;
        for (Graph.Edge e = g.firstEdge(u); e != null; e = e.next) {
            if (count >= buf.length) {
                throw new AssertionError("adjacency list cycle or too long at vertex " + u);
            }
            buf[count++] = e.to;
        }
        int[] out = new int[count];
        for (int i = 0; i < count; i++) {
            out[i] = buf[i];
        }
        return out;
    }

    private static void checkOrder(Graph g, int u, int... expected) {
        int[] actual = neighbors(g, u);
        check(actual.length == expected.length,
                "neighbor count at " + u + ": expected " + expected.length
                        + " but was " + actual.length);
        for (int i = 0; i < expected.length; i++) {
            checkInt(expected[i], actual[i], "neighbor order at " + u + " position " + i);
        }
    }

    // Full structural invariant: mirror edges, no self-loops or duplicates,
    // non-negative weights, and total list nodes equal to 2 * edgeCount.
    private static void checkInvariants(Graph g) {
        int n = g.vertexCount();
        check(n >= 0, "vertexCount should not be negative");
        check(g.edgeCount() >= 0, "edgeCount should not be negative");

        int totalNodes = 0;
        for (int u = 0; u < n; u++) {
            boolean[] seen = new boolean[n];
            int steps = 0;
            Graph.Edge e = g.firstEdge(u);
            while (e != null) {
                steps++;
                if (steps > n) {
                    throw new AssertionError("adjacency list cycle or too long at vertex " + u);
                }
                check(e.to >= 0 && e.to < n, "list endpoint out of range at vertex " + u);
                check(e.to != u, "self-loop stored at vertex " + u);
                check(!seen[e.to], "duplicate neighbor " + e.to + " in list of " + u);
                seen[e.to] = true;
                check(e.weight >= 0, "negative weight stored at vertex " + u);
                check(g.hasEdge(u, e.to), "hasEdge missing list edge " + u + "-" + e.to);
                check(g.hasEdge(e.to, u), "hasEdge missing mirror edge " + e.to + "-" + u);
                checkInt(e.weight, g.getWeight(u, e.to),
                        "list weight mismatch " + u + "->" + e.to);
                checkInt(e.weight, g.getWeight(e.to, u),
                        "mirror weight mismatch " + e.to + "->" + u);
                totalNodes++;
                e = e.next;
            }
        }
        checkInt(2 * g.edgeCount(), totalNodes, "total adjacency nodes vs 2*edgeCount");
    }

    private static Graph starAtZero() {
        Graph g = new Graph(4);
        g.addEdge(0, 1, 5);
        g.addEdge(0, 2, 6);
        g.addEdge(0, 3, 7);
        return g;
    }

    // ---------------------------------------------------------------
    // Tests.
    // ---------------------------------------------------------------
    private static void testConstructorEdges() throws Exception {
        checkThrows(IllegalArgumentException.class, () -> new Graph(-1), "negative vertex count");

        Graph empty = new Graph(0);
        checkInt(0, empty.vertexCount(), "empty vertexCount");
        checkInt(0, empty.edgeCount(), "empty edgeCount");
        checkThrows(IllegalArgumentException.class, () -> empty.addEdge(0, 0, 1), "add on empty graph");
        checkThrows(IllegalArgumentException.class, () -> empty.updateWeight(0, 0, 1), "update on empty graph");
        checkThrows(IllegalArgumentException.class, () -> empty.removeEdge(0, 0), "remove on empty graph");
        checkThrows(IllegalArgumentException.class, () -> empty.hasEdge(0, 0), "hasEdge on empty graph");
        checkThrows(IllegalArgumentException.class, () -> empty.getWeight(0, 0), "getWeight on empty graph");
        checkInvariants(empty);

        Graph one = new Graph(1);
        checkInt(1, one.vertexCount(), "one-vertex vertexCount");
        checkInt(0, one.edgeCount(), "one-vertex edgeCount");
        checkThrows(IllegalArgumentException.class, () -> one.addEdge(0, 0, 0), "self-loop on one-vertex graph");
        checkInvariants(one);
    }

    private static void testAddEdgeBasic() throws Exception {
        Graph g = new Graph(4);
        check(g.addEdge(0, 1, 5), "add should return true");
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after add");
        checkOrder(g, 0, 1);
        checkOrder(g, 1, 0);
        checkInvariants(g);
    }

    private static void testAddDuplicateSameWeight() throws Exception {
        Graph g = new Graph(3);
        check(g.addEdge(0, 1, 5), "first add");
        check(!g.addEdge(0, 1, 5), "duplicate add should return false");
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after duplicate add");
        checkOrder(g, 0, 1);
        checkOrder(g, 1, 0);
        checkInvariants(g);
    }

    private static void testAddDuplicateDifferentWeight() throws Exception {
        Graph g = new Graph(3);
        check(g.addEdge(0, 1, 5), "first add");
        check(!g.addEdge(0, 1, 9), "duplicate add with different weight should return false");
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after duplicate add");
        checkOrder(g, 0, 1);
        checkOrder(g, 1, 0);
        checkInvariants(g);
    }

    private static void testAddDuplicateReversed() throws Exception {
        Graph g = new Graph(3);
        check(g.addEdge(0, 1, 5), "first add");
        check(!g.addEdge(1, 0, 9), "reverse duplicate add should return false");
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after reverse duplicate add");
        checkOrder(g, 0, 1);
        checkOrder(g, 1, 0);
        checkInvariants(g);
    }

    private static void testAddDuplicateNegativeThrows() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        checkThrows(IllegalArgumentException.class, () -> g.addEdge(0, 1, -1),
                "negative weight is rejected before duplicate check");
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after rejected duplicate");
        checkInvariants(g);
    }

    private static void testAddNegativeWeights() throws Exception {
        Graph g = new Graph(3);
        checkThrows(IllegalArgumentException.class, () -> g.addEdge(0, 1, -1), "add weight -1");
        checkAbsent(g, 0, 1);
        checkInt(0, g.edgeCount(), "edgeCount after negative weight -1");

        checkThrows(IllegalArgumentException.class, () -> g.addEdge(1, 2, Integer.MIN_VALUE),
                "add Integer.MIN_VALUE weight");
        checkAbsent(g, 1, 2);
        checkInt(0, g.edgeCount(), "edgeCount after Integer.MIN_VALUE");
        checkInvariants(g);
    }

    private static void testAddSelfLoop() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        checkThrows(IllegalArgumentException.class, () -> g.addEdge(0, 0, 1), "self-loop add");
        checkAbsent(g, 0, 0);
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after self-loop rejection");
        checkOrder(g, 0, 1);
        checkInvariants(g);
    }

    private static void testAddOutOfRange() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 2, 4);
        checkThrows(IllegalArgumentException.class, () -> g.addEdge(-1, 0, 1), "negative vertex");
        checkThrows(IllegalArgumentException.class, () -> g.addEdge(0, 3, 1), "vertex equal to n");
        checkThrows(IllegalArgumentException.class, () -> g.addEdge(3, 3, 1), "both vertices equal to n");
        checkThrows(IllegalArgumentException.class, () -> g.addEdge(0, 100, 1), "far vertex");
        checkThrows(IllegalArgumentException.class, () -> g.addEdge(-1, -1, -1),
                "range check happens before negative weight and self-loop");
        checkEdge(g, 0, 2, 4);
        checkInt(1, g.edgeCount(), "edgeCount after out-of-range rejections");
        checkOrder(g, 0, 2);
        checkOrder(g, 1);
        checkOrder(g, 2, 0);
        checkInvariants(g);
    }

    private static void testZeroWeightAllowed() throws Exception {
        Graph g = new Graph(3);
        check(g.addEdge(0, 1, 0), "zero-weight edge should be accepted");
        checkEdge(g, 0, 1, 0);
        check(g.hasEdge(0, 1), "zero-weight edge exists forward");
        check(g.hasEdge(1, 0), "zero-weight edge exists backward");
        checkInt(0, g.getWeight(0, 1), "zero-weight forward getWeight");
        checkInt(0, g.getWeight(1, 0), "zero-weight backward getWeight");
        checkInt(1, g.edgeCount(), "edgeCount after zero-weight add");
        checkAbsent(g, 0, 2);
        check(g.removeEdge(0, 1), "zero-weight edge can be removed");
        checkAbsent(g, 0, 1);
        checkInt(0, g.edgeCount(), "edgeCount after zero-weight removal");
        checkInvariants(g);
    }

    private static void testMaxWeight() throws Exception {
        Graph g = new Graph(2);
        check(g.addEdge(0, 1, Integer.MAX_VALUE), "max weight add");
        checkEdge(g, 0, 1, Integer.MAX_VALUE);
        checkInt(1, g.edgeCount(), "edgeCount after max weight add");
        checkInvariants(g);
    }

    private static void testUpdateBothDirections() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        check(g.updateWeight(0, 1, 9), "update should return true");
        checkEdge(g, 0, 1, 9);
        checkInt(1, g.edgeCount(), "edgeCount after update");
        checkOrder(g, 0, 1);
        checkOrder(g, 1, 0);
        checkInvariants(g);
    }

    private static void testUpdateReversedArguments() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        check(g.updateWeight(1, 0, 7), "reversed update should return true");
        checkEdge(g, 0, 1, 7);
        checkInt(1, g.edgeCount(), "edgeCount after reversed update");
        checkInvariants(g);
    }

    private static void testUpdateToZero() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        check(g.updateWeight(0, 1, 0), "update to zero should return true");
        checkEdge(g, 0, 1, 0);
        check(g.hasEdge(0, 1), "updated-to-zero edge still exists");
        checkInt(1, g.edgeCount(), "edgeCount after update to zero");
        checkInvariants(g);
    }

    private static void testUpdateNegativeWeight() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        checkThrows(IllegalArgumentException.class, () -> g.updateWeight(0, 1, -1),
                "update weight -1");
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after negative update");

        checkThrows(IllegalArgumentException.class, () -> g.updateWeight(0, 1, Integer.MIN_VALUE),
                "update Integer.MIN_VALUE weight");
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after MIN_VALUE update");

        checkThrows(IllegalArgumentException.class, () -> g.updateWeight(1, 0, -5),
                "reversed negative update");
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after reversed negative update");
        checkInvariants(g);
    }

    private static void testUpdateAbsentEdge() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        check(!g.updateWeight(0, 2, 4), "update absent edge should return false");
        checkAbsent(g, 0, 2);
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after absent update");
        checkOrder(g, 0, 1);
        checkOrder(g, 2);
        checkInvariants(g);
    }

    private static void testUpdateAbsentNegativeThrows() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        checkThrows(IllegalArgumentException.class, () -> g.updateWeight(0, 2, -4),
                "negative weight is rejected before absence check");
        checkAbsent(g, 0, 2);
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after rejected absent update");
        checkInvariants(g);
    }

    private static void testUpdateSelfLoop() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        g.addEdge(0, 2, 6);
        check(!g.updateWeight(0, 0, 4), "update self-loop with non-negative weight returns false");
        checkAbsent(g, 0, 0);
        checkEdge(g, 0, 1, 5);
        checkEdge(g, 0, 2, 6);
        checkInt(2, g.edgeCount(), "edgeCount after self-loop update attempt");

        checkThrows(IllegalArgumentException.class, () -> g.updateWeight(0, 0, -1),
                "negative weight on self-loop update throws");
        checkAbsent(g, 0, 0);
        checkEdge(g, 0, 1, 5);
        checkEdge(g, 0, 2, 6);
        checkInt(2, g.edgeCount(), "edgeCount after negative self-loop update");
        checkInvariants(g);
    }

    private static void testUpdateOutOfRange() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(1, 2, 7);
        checkThrows(IllegalArgumentException.class, () -> g.updateWeight(-1, 1, 4), "negative vertex");
        checkThrows(IllegalArgumentException.class, () -> g.updateWeight(1, 3, 4), "vertex equal to n");
        checkThrows(IllegalArgumentException.class, () -> g.updateWeight(3, 3, 4), "both vertices equal to n");
        checkThrows(IllegalArgumentException.class, () -> g.updateWeight(1, 100, 4), "far vertex");
        checkEdge(g, 1, 2, 7);
        checkInt(1, g.edgeCount(), "edgeCount after out-of-range updates");
        checkInvariants(g);
    }

    private static void testUpdateIsolatesTarget() throws Exception {
        Graph g = new Graph(4);
        g.addEdge(0, 1, 5);
        g.addEdge(0, 2, 5);
        g.addEdge(1, 2, 5);
        check(g.updateWeight(0, 1, 7), "update target edge");
        checkEdge(g, 0, 1, 7);
        checkEdge(g, 0, 2, 5);
        checkEdge(g, 1, 2, 5);
        checkInt(3, g.edgeCount(), "edgeCount after isolated update");
        checkOrder(g, 0, 2, 1);
        checkOrder(g, 1, 2, 0);
        checkOrder(g, 2, 1, 0);
        checkInvariants(g);
    }

    private static void testRemoveBasic() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        check(g.removeEdge(0, 1), "remove should return true");
        checkAbsent(g, 0, 1);
        checkInt(0, g.edgeCount(), "edgeCount after remove");
        checkOrder(g, 0);
        checkOrder(g, 1);
        checkInvariants(g);
    }

    private static void testRemoveReversed() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        check(g.removeEdge(1, 0), "reversed remove should return true");
        checkAbsent(g, 0, 1);
        checkInt(0, g.edgeCount(), "edgeCount after reversed remove");
        checkOrder(g, 0);
        checkOrder(g, 1);
        checkInvariants(g);
    }

    private static void testRemoveTwiceAndMissing() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 5);
        g.addEdge(1, 2, 7);
        check(g.removeEdge(0, 1), "first remove");
        checkAbsent(g, 0, 1);
        checkEdge(g, 1, 2, 7);
        checkInt(1, g.edgeCount(), "edgeCount after first remove");

        check(!g.removeEdge(0, 1), "second remove should return false");
        checkAbsent(g, 0, 1);
        checkEdge(g, 1, 2, 7);
        checkInt(1, g.edgeCount(), "edgeCount after second remove");

        check(!g.removeEdge(0, 2), "remove non-adjacent pair should return false");
        checkAbsent(g, 0, 2);
        checkEdge(g, 1, 2, 7);
        checkInt(1, g.edgeCount(), "edgeCount after missing remove");
        checkOrder(g, 0);
        checkOrder(g, 1, 2);
        checkOrder(g, 2, 1);
        checkInvariants(g);
    }

    private static void testRemoveMissingSameWeight() throws Exception {
        Graph g = new Graph(4);
        g.addEdge(0, 1, 5);
        g.addEdge(0, 2, 5);
        check(!g.removeEdge(0, 3), "removing missing edge should return false");
        checkAbsent(g, 0, 3);
        checkEdge(g, 0, 1, 5);
        checkEdge(g, 0, 2, 5);
        checkInt(2, g.edgeCount(), "edgeCount after missing same-weight remove");
        checkOrder(g, 0, 2, 1);
        checkInvariants(g);
    }

    private static void testRemoveSelfLoop() throws Exception {
        Graph g = new Graph(2);
        g.addEdge(0, 1, 5);
        check(!g.removeEdge(0, 0), "remove self-loop should return false without throwing");
        checkAbsent(g, 0, 0);
        checkEdge(g, 0, 1, 5);
        checkInt(1, g.edgeCount(), "edgeCount after self-loop removal attempt");
        checkInvariants(g);
    }

    private static void testRemoveOutOfRange() throws Exception {
        Graph g = new Graph(3);
        g.addEdge(0, 2, 4);
        checkThrows(IllegalArgumentException.class, () -> g.removeEdge(-1, 0), "negative vertex");
        checkThrows(IllegalArgumentException.class, () -> g.removeEdge(0, 3), "vertex equal to n");
        checkThrows(IllegalArgumentException.class, () -> g.removeEdge(3, 3), "both vertices equal to n");
        checkThrows(IllegalArgumentException.class, () -> g.removeEdge(0, 100), "far vertex");
        checkEdge(g, 0, 2, 4);
        checkInt(1, g.edgeCount(), "edgeCount after out-of-range removals");
        checkInvariants(g);
    }

    private static void testRemoveHead() throws Exception {
        Graph g = starAtZero();
        checkOrder(g, 0, 3, 2, 1);
        check(g.removeEdge(0, 3), "remove list head");
        checkAbsent(g, 0, 3);
        checkEdge(g, 0, 1, 5);
        checkEdge(g, 0, 2, 6);
        checkOrder(g, 0, 2, 1);
        checkOrder(g, 1, 0);
        checkOrder(g, 2, 0);
        checkOrder(g, 3);
        checkInt(2, g.edgeCount(), "edgeCount after head removal");
        checkInvariants(g);
    }

    private static void testRemoveMiddle() throws Exception {
        Graph g = starAtZero();
        checkOrder(g, 0, 3, 2, 1);
        check(g.removeEdge(0, 2), "remove list middle");
        checkAbsent(g, 0, 2);
        checkEdge(g, 0, 1, 5);
        checkEdge(g, 0, 3, 7);
        checkOrder(g, 0, 3, 1);
        checkOrder(g, 1, 0);
        checkOrder(g, 2);
        checkOrder(g, 3, 0);
        checkInt(2, g.edgeCount(), "edgeCount after middle removal");
        checkInvariants(g);
    }

    private static void testRemoveTail() throws Exception {
        Graph g = starAtZero();
        checkOrder(g, 0, 3, 2, 1);
        check(g.removeEdge(0, 1), "remove list tail");
        checkAbsent(g, 0, 1);
        checkEdge(g, 0, 2, 6);
        checkEdge(g, 0, 3, 7);
        checkOrder(g, 0, 3, 2);
        checkOrder(g, 1);
        checkOrder(g, 2, 0);
        checkOrder(g, 3, 0);
        checkInt(2, g.edgeCount(), "edgeCount after tail removal");
        checkInvariants(g);
    }

    private static void testRemoveCounterpartPositions() throws Exception {
        Graph g = new Graph(5);
        check(g.addEdge(1, 0, 10), "add 1-0");
        check(g.addEdge(2, 0, 20), "add 2-0");
        check(g.addEdge(3, 0, 30), "add 3-0");
        check(g.addEdge(4, 0, 40), "add 4-0");
        checkOrder(g, 0, 4, 3, 2, 1);
        checkInt(4, g.edgeCount(), "edgeCount after star build");
        checkInvariants(g);

        check(g.removeEdge(1, 0), "remove counterpart at tail of adj[0]");
        checkAbsent(g, 1, 0);
        checkEdge(g, 2, 0, 20);
        checkEdge(g, 3, 0, 30);
        checkEdge(g, 4, 0, 40);
        checkOrder(g, 0, 4, 3, 2);
        checkOrder(g, 1);
        checkInt(3, g.edgeCount(), "edgeCount after tail counterpart removal");
        checkInvariants(g);

        check(g.removeEdge(3, 0), "remove counterpart at middle of adj[0]");
        checkAbsent(g, 3, 0);
        checkEdge(g, 2, 0, 20);
        checkEdge(g, 4, 0, 40);
        checkOrder(g, 0, 4, 2);
        checkOrder(g, 3);
        checkInt(2, g.edgeCount(), "edgeCount after middle counterpart removal");
        checkInvariants(g);

        check(g.removeEdge(4, 0), "remove counterpart at head of adj[0]");
        checkAbsent(g, 4, 0);
        checkEdge(g, 2, 0, 20);
        checkOrder(g, 0, 2);
        checkOrder(g, 4);
        checkInt(1, g.edgeCount(), "edgeCount after head counterpart removal");
        checkInvariants(g);

        check(g.removeEdge(2, 0), "remove last neighbor");
        checkAbsent(g, 2, 0);
        checkOrder(g, 0);
        checkOrder(g, 2);
        checkInt(0, g.edgeCount(), "edgeCount after removing last neighbor");
        checkInvariants(g);

        check(g.addEdge(2, 0, 99), "re-add after list emptied");
        checkEdge(g, 2, 0, 99);
        checkOrder(g, 0, 2);
        checkOrder(g, 2, 0);
        checkInt(1, g.edgeCount(), "edgeCount after re-add");
        checkInvariants(g);
    }

    private static void testDuplicateAddsLeaveSingleNode() throws Exception {
        Graph g = new Graph(2);
        check(g.addEdge(0, 1, 6), "first add");
        for (int i = 0; i < 5; i++) {
            check(!g.addEdge(0, 1, 6), "repeated duplicate add " + i);
        }
        checkEdge(g, 0, 1, 6);
        checkOrder(g, 0, 1);
        checkOrder(g, 1, 0);
        checkInt(1, g.edgeCount(), "edgeCount after duplicate adds");

        check(g.removeEdge(0, 1), "single remove should remove the pair");
        checkAbsent(g, 0, 1);
        checkOrder(g, 0);
        checkOrder(g, 1);
        checkInt(0, g.edgeCount(), "edgeCount after removing duplicated edge");

        check(g.addEdge(0, 1, 8), "re-add with new weight");
        checkEdge(g, 0, 1, 8);
        checkOrder(g, 0, 1);
        checkOrder(g, 1, 0);
        checkInt(1, g.edgeCount(), "edgeCount after re-add");
        checkInvariants(g);
    }

    private static void testGetWeightAbsent() throws Exception {
        Graph g = new Graph(4);
        g.addEdge(0, 1, 0);
        checkInt(0, g.getWeight(0, 1), "zero weight forward");
        checkInt(0, g.getWeight(1, 0), "zero weight backward");
        checkInt(-1, g.getWeight(0, 2), "absent pair forward");
        checkInt(-1, g.getWeight(2, 0), "absent pair backward");
        checkInt(-1, g.getWeight(0, 0), "self-loop query");
        checkInt(-1, g.getWeight(3, 3), "self-loop query on isolated vertex");
        checkInt(-1, g.getWeight(2, 3), "two isolated vertices");
        checkInt(-1, g.getWeight(3, 0), "isolated to connected vertex");
        checkThrows(IllegalArgumentException.class, () -> g.getWeight(-1, 0), "negative vertex");
        checkThrows(IllegalArgumentException.class, () -> g.getWeight(0, 4), "vertex equal to n");
        checkThrows(IllegalArgumentException.class, () -> g.getWeight(4, 4), "both vertices equal to n");

        check(g.removeEdge(0, 1), "remove zero-weight edge");
        checkInt(-1, g.getWeight(0, 1), "removed edge forward");
        checkInt(-1, g.getWeight(1, 0), "removed edge backward");
        checkInt(-1, g.getWeight(0, 2), "never-added pair after removal");
        checkInvariants(g);
    }

    private static void testHasEdgeAbsent() throws Exception {
        Graph g = new Graph(4);
        g.addEdge(0, 1, 3);
        g.addEdge(1, 3, 4);
        check(!g.hasEdge(0, 3), "path-connected pair is not a direct edge");
        check(!g.hasEdge(3, 0), "path-connected reverse pair is not a direct edge");
        check(!g.hasEdge(0, 2), "isolated vertex pair");
        check(!g.hasEdge(2, 0), "isolated vertex reverse pair");
        check(!g.hasEdge(2, 2), "self-loop on isolated vertex");
        check(!g.hasEdge(0, 0), "self-loop on connected vertex");
        check(g.hasEdge(0, 1), "direct edge exists forward");
        check(g.hasEdge(1, 0), "direct edge exists backward");
        checkThrows(IllegalArgumentException.class, () -> g.hasEdge(-1, 0), "negative vertex");
        checkThrows(IllegalArgumentException.class, () -> g.hasEdge(0, 4), "vertex equal to n");
        checkThrows(IllegalArgumentException.class, () -> g.hasEdge(4, 4), "both vertices equal to n");

        check(g.removeEdge(0, 1), "remove edge 0-1");
        check(!g.hasEdge(0, 1), "removed edge absent forward");
        check(!g.hasEdge(1, 0), "removed edge absent backward");
        check(g.hasEdge(1, 3), "remaining edge still present forward");
        check(g.hasEdge(3, 1), "remaining edge still present backward");
        checkInvariants(g);
    }

    private static void testEdgeCountConsistency() throws Exception {
        Graph g = new Graph(5);
        checkInt(0, g.edgeCount(), "fresh edgeCount");

        check(g.addEdge(0, 1, 5), "add 0-1");
        checkInt(1, g.edgeCount(), "after add 0-1");
        check(!g.addEdge(1, 0, 9), "duplicate add 1-0");
        checkInt(1, g.edgeCount(), "after duplicate add");
        checkThrows(IllegalArgumentException.class, () -> g.addEdge(0, 2, -1), "negative add");
        checkInt(1, g.edgeCount(), "after negative add");
        checkThrows(IllegalArgumentException.class, () -> g.addEdge(2, 2, 1), "self-loop add");
        checkInt(1, g.edgeCount(), "after self-loop add");
        checkThrows(IllegalArgumentException.class, () -> g.addEdge(0, 5, 1), "out-of-range add");
        checkInt(1, g.edgeCount(), "after out-of-range add");

        check(g.addEdge(1, 2, 0), "add 1-2 zero weight");
        checkInt(2, g.edgeCount(), "after add 1-2");
        check(g.addEdge(2, 3, 7), "add 2-3");
        checkInt(3, g.edgeCount(), "after add 2-3");
        check(g.updateWeight(1, 2, 4), "update 1-2");
        checkInt(3, g.edgeCount(), "after update");
        check(!g.updateWeight(0, 4, 1), "absent update 0-4");
        checkInt(3, g.edgeCount(), "after absent update");
        checkThrows(IllegalArgumentException.class, () -> g.updateWeight(2, 3, -1), "negative update");
        checkInt(3, g.edgeCount(), "after negative update");

        check(!g.removeEdge(0, 3), "remove missing 0-3");
        checkInt(3, g.edgeCount(), "after missing remove");
        check(g.removeEdge(1, 2), "remove 1-2");
        checkInt(2, g.edgeCount(), "after remove 1-2");
        check(!g.removeEdge(1, 2), "remove 1-2 again");
        checkInt(2, g.edgeCount(), "after second remove 1-2");
        check(g.removeEdge(3, 2), "remove 3-2 reversed");
        checkInt(1, g.edgeCount(), "after remove 3-2");
        checkEdge(g, 0, 1, 5);
        checkOrder(g, 0, 1);
        checkOrder(g, 1, 0);
        checkOrder(g, 2);
        checkOrder(g, 3);
        checkInvariants(g);

        check(g.removeEdge(0, 1), "remove 0-1");
        checkInt(0, g.edgeCount(), "after remove 0-1");
        check(g.addEdge(0, 1, 8), "re-add 0-1");
        checkInt(1, g.edgeCount(), "after re-add");
        check(g.removeEdge(0, 1), "remove re-added 0-1");
        checkInt(0, g.edgeCount(), "after remove re-added");
        checkInvariants(g);
    }

    private static void testAdjacencyInvariants() throws Exception {
        Graph g = new Graph(5);
        checkInvariants(g);

        check(g.addEdge(0, 1, 4), "add 0-1");
        checkInvariants(g);
        check(g.addEdge(0, 2, 0), "add 0-2");
        checkInvariants(g);
        check(g.addEdge(1, 2, 7), "add 1-2");
        checkInvariants(g);
        check(g.addEdge(2, 3, 1), "add 2-3");
        checkInvariants(g);
        check(g.addEdge(3, 4, 2), "add 3-4");
        checkInvariants(g);
        check(g.addEdge(1, 4, 9), "add 1-4");
        checkInvariants(g);
        check(g.addEdge(0, 4, 3), "add 0-4");
        checkInvariants(g);
        check(!g.addEdge(0, 1, 4), "duplicate add 0-1");
        checkInvariants(g);
        check(g.updateWeight(0, 1, 5), "update 0-1");
        checkInvariants(g);
        check(g.updateWeight(2, 3, 0), "update 2-3");
        checkInvariants(g);

        check(g.removeEdge(0, 2), "remove 0-2");
        checkAbsent(g, 0, 2);
        checkEdge(g, 0, 1, 5);
        checkEdge(g, 1, 2, 7);
        checkEdge(g, 0, 4, 3);
        checkInvariants(g);
        check(g.removeEdge(1, 2), "remove 1-2");
        checkAbsent(g, 1, 2);
        checkEdge(g, 2, 3, 0);
        checkEdge(g, 1, 4, 9);
        checkInvariants(g);
        check(g.removeEdge(3, 4), "remove 3-4");
        checkAbsent(g, 3, 4);
        checkEdge(g, 2, 3, 0);
        checkEdge(g, 3, 2, 0);
        checkInvariants(g);
        check(g.removeEdge(1, 4), "remove 1-4");
        checkAbsent(g, 1, 4);
        checkInvariants(g);
        check(g.removeEdge(2, 3), "remove 2-3");
        checkAbsent(g, 2, 3);
        checkInvariants(g);
        check(g.removeEdge(0, 1), "remove 0-1");
        checkAbsent(g, 0, 1);
        checkEdge(g, 0, 4, 3);
        checkInvariants(g);
        check(g.removeEdge(0, 4), "remove 0-4");
        checkAbsent(g, 0, 4);
        checkInt(0, g.edgeCount(), "all edges removed");
        checkInvariants(g);
    }

    // ---------------------------------------------------------------
    // Fuzz test: compare Graph against a simple adjacency-matrix model.
    // ---------------------------------------------------------------
    private static void testFuzzAgainstMatrixModel() throws Exception {
        int[] sizes = {0, 1, 2, 3, 5, 8, 12};
        for (int si = 0; si < sizes.length; si++) {
            for (int seedIndex = 0; seedIndex < 6; seedIndex++) {
                int seed = 100 * (si + 1) + seedIndex;
                runFuzz(sizes[si], seed, 1200);
            }
        }
    }

    private static boolean outOfRange(int v, int n) {
        return v < 0 || v >= n;
    }

    private static int pickVertex(Random rnd, int n) {
        if (n == 0) {
            return rnd.nextBoolean() ? -1 : 0;
        }
        int r = rnd.nextInt(100);
        if (r < 8) {
            return -1;
        }
        if (r < 16) {
            return n;
        }
        if (r < 18) {
            return n + 1;
        }
        return rnd.nextInt(n);
    }

    private static int pickWeight(Random rnd) {
        int r = rnd.nextInt(100);
        if (r < 10) {
            return -1 - rnd.nextInt(1000);
        }
        if (r < 13) {
            return Integer.MIN_VALUE;
        }
        if (r < 33) {
            return 0;
        }
        if (r < 40) {
            return Integer.MAX_VALUE;
        }
        if (r < 90) {
            return rnd.nextInt(1000);
        }
        return rnd.nextInt(Integer.MAX_VALUE);
    }

    private static void checkModel(Graph g, int n, int[][] model, int modelCount, String ctx) {
        checkInt(n, g.vertexCount(), ctx + ": vertexCount");
        checkInt(modelCount, g.edgeCount(), ctx + ": edgeCount");
        for (int u = 0; u < n; u++) {
            for (int v = 0; v < n; v++) {
                int w = model[u][v];
                check(g.hasEdge(u, v) == (w != -1),
                        ctx + ": hasEdge(" + u + "," + v + ") expected " + (w != -1));
                checkInt(w, g.getWeight(u, v), ctx + ": getWeight(" + u + "," + v + ")");
                checkInt(w, model[v][u], ctx + ": model symmetry at " + u + "," + v);
            }
        }
        checkInvariants(g);
    }

    private static void runFuzz(int n, int seed, int steps) throws Exception {
        Random rnd = new Random(seed);
        Graph g = new Graph(n);
        int[][] model = new int[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                model[i][j] = -1;
            }
        }
        int modelCount = 0;

        for (int step = 0; step < steps; step++) {
            int op = rnd.nextInt(100);
            String base = "n=" + n + " seed=" + seed + " step=" + step;

            if (op < 25) {
                int u = pickVertex(rnd, n);
                int v = pickVertex(rnd, n);
                int w = pickWeight(rnd);
                String ctx = base + " addEdge(" + u + "," + v + "," + w + ")";
                if (outOfRange(u, n) || outOfRange(v, n) || u == v || w < 0) {
                    checkThrows(IllegalArgumentException.class, () -> g.addEdge(u, v, w), ctx);
                } else {
                    boolean expected = model[u][v] == -1;
                    boolean actual = g.addEdge(u, v, w);
                    check(actual == expected, ctx + ": expected " + expected + " but got " + actual);
                    if (expected) {
                        model[u][v] = w;
                        model[v][u] = w;
                        modelCount++;
                    }
                }
            } else if (op < 45) {
                int u = pickVertex(rnd, n);
                int v = pickVertex(rnd, n);
                int w = pickWeight(rnd);
                String ctx = base + " updateWeight(" + u + "," + v + "," + w + ")";
                if (outOfRange(u, n) || outOfRange(v, n) || w < 0) {
                    checkThrows(IllegalArgumentException.class, () -> g.updateWeight(u, v, w), ctx);
                } else {
                    boolean expected = model[u][v] != -1;
                    boolean actual = g.updateWeight(u, v, w);
                    check(actual == expected, ctx + ": expected " + expected + " but got " + actual);
                    if (expected) {
                        model[u][v] = w;
                        model[v][u] = w;
                    }
                }
            } else if (op < 65) {
                int u = pickVertex(rnd, n);
                int v = pickVertex(rnd, n);
                String ctx = base + " removeEdge(" + u + "," + v + ")";
                if (outOfRange(u, n) || outOfRange(v, n)) {
                    checkThrows(IllegalArgumentException.class, () -> g.removeEdge(u, v), ctx);
                } else {
                    boolean expected = model[u][v] != -1;
                    boolean actual = g.removeEdge(u, v);
                    check(actual == expected, ctx + ": expected " + expected + " but got " + actual);
                    if (expected) {
                        model[u][v] = -1;
                        model[v][u] = -1;
                        modelCount--;
                    }
                }
            } else if (op < 82) {
                int u = pickVertex(rnd, n);
                int v = pickVertex(rnd, n);
                String ctx = base + " hasEdge(" + u + "," + v + ")";
                if (outOfRange(u, n) || outOfRange(v, n)) {
                    checkThrows(IllegalArgumentException.class, () -> g.hasEdge(u, v), ctx);
                } else {
                    boolean expected = model[u][v] != -1;
                    boolean actual = g.hasEdge(u, v);
                    check(actual == expected, ctx + ": expected " + expected + " but got " + actual);
                }
            } else {
                int u = pickVertex(rnd, n);
                int v = pickVertex(rnd, n);
                String ctx = base + " getWeight(" + u + "," + v + ")";
                if (outOfRange(u, n) || outOfRange(v, n)) {
                    checkThrows(IllegalArgumentException.class, () -> g.getWeight(u, v), ctx);
                } else {
                    int expected = model[u][v];
                    int actual = g.getWeight(u, v);
                    checkInt(expected, actual, ctx);
                }
            }

            checkModel(g, n, model, modelCount, base);
        }
    }
}
