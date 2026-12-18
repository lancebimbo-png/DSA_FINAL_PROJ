// TownTest.java: checks that the Digos City map data in Town is valid (plain Java, no JUnit).
public class TownTest {

    @FunctionalInterface
    private interface Test {
        void run();
    }

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        run("26 barangays, each with a position on the map", TownTest::testSizes);
        run("every road joins two different real places, minutes >= 0", TownTest::testRoadEnds);
        run("no road is listed twice", TownTest::testNoDuplicateRoads);
        run("every barangay can be reached from Zone 1", TownTest::testConnected);
        run("units start at real barangays, with ids 1 to UNIT_COUNT", TownTest::testUnits);
        run("place() finds names and rejects unknown ones", TownTest::testPlaceLookup);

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
            System.out.println("FAIL " + name + ": " + t);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void testSizes() {
        check(Town.PLACE.length == 26, "places: " + Town.PLACE.length);
        check(Town.X.length == 26 && Town.Y.length == 26, "positions");
        for (int p = 0; p < 26; p++) {
            check(Town.X[p] >= 0 && Town.X[p] <= 100 && Town.Y[p] >= 0 && Town.Y[p] <= 100,
                    "position of " + Town.PLACE[p] + " is outside 0..100");
        }
    }

    private static void testRoadEnds() {
        for (int[] r : Town.ROADS) {
            check(r.length == 3, "a road needs { place, place, minutes }");
            check(r[0] >= 0 && r[0] < 26 && r[1] >= 0 && r[1] < 26, "bad place in a road");
            check(r[0] != r[1], "road from a place to itself: " + Town.PLACE[r[0]]);
            check(r[2] >= 0, "negative minutes");
        }
    }

    private static void testNoDuplicateRoads() {
        Graph g = new Graph(Town.PLACE.length);
        for (int[] r : Town.ROADS) {
            // addEdge returns false if the road (in either direction) is already there.
            check(g.addEdge(r[0], r[1], r[2]),
                    "listed twice: " + Town.PLACE[r[0]] + " - " + Town.PLACE[r[1]]);
        }
    }

    private static void testConnected() {
        Dijkstra.Result r = Dijkstra.run(Town.buildGraph(), Town.place("Zone 1 (Poblacion)"));
        for (int p = 0; p < 26; p++) {
            check(r.reachable(p), "cannot reach " + Town.PLACE[p]);
        }
    }

    private static void testUnits() {
        Dispatcher d = new Dispatcher(Town.buildGraph());
        Town.addUnits(d);
        check(d.freeUnitCount() == Town.UNIT_COUNT, "free units: " + d.freeUnitCount());
        for (int id = 1; id <= Town.UNIT_COUNT; id++) {
            check(d.getUnit(id) != null, "no unit " + id);
        }
    }

    private static void testPlaceLookup() {
        check(Town.PLACE[Town.place("Matti")].equals("Matti"), "Matti");
        check(Town.place("Aplaya") == 0, "Aplaya should be first");
        try {
            Town.place("Davao");
        } catch (IllegalArgumentException e) {
            return;
        }
        throw new AssertionError("unknown name should throw");
    }
}
