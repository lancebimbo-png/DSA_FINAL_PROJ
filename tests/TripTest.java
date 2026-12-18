// TripTest.java: tests for Trip (plain Java, no JUnit).
public class TripTest {

    @FunctionalInterface
    private interface Test {
        void run();
    }

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        run("total is the sum of the road times", TripTest::testTotal);
        run("ETA counts down and rounds up", TripTest::testMinutesLeft);
        run("arrived exactly at start + total", TripTest::testArrived);
        run("position on each road", TripTest::testPosition);
        run("before the start: at the first place", TripTest::testBeforeStart);
        run("after arrival: stays at the last place", TripTest::testAfterArrival);
        run("0-minute roads are skipped", TripTest::testZeroMinuteRoad);
        run("unit already at the incident", TripTest::testOnePlaceRoute);
        run("later road changes do not affect the trip", TripTest::testRoadChangesLater);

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

    private static void checkNear(double expected, double actual, String what) {
        if (Math.abs(expected - actual) > 1e-9) {
            throw new AssertionError(what + ": expected " + expected + " but was " + actual);
        }
    }

    // 0 --4-- 1 --2-- 2 --0-- 3 --6-- 4, driven from place 0 to place 4.
    private static Graph roads() {
        Graph g = new Graph(5);
        g.addEdge(0, 1, 4);
        g.addEdge(1, 2, 2);
        g.addEdge(2, 3, 0);
        g.addEdge(3, 4, 6);
        return g;
    }

    private static Trip trip(double start) {
        return new Trip(new int[] { 0, 1, 2, 3, 4 }, roads(), start);
    }

    private static void testTotal() {
        checkNear(12, trip(0).total, "total");
    }

    private static void testMinutesLeft() {
        Trip t = trip(10);
        checkNear(12, t.minutesLeft(10), "at the start");
        checkNear(9, t.minutesLeft(13.5), "3.5 minutes in");
        checkNear(1, t.minutesLeft(21.9), "0.1 minutes left rounds up");
        checkNear(0, t.minutesLeft(22), "at arrival");
        checkNear(0, t.minutesLeft(30), "after arrival");
    }

    private static void testArrived() {
        Trip t = trip(10);
        if (t.arrived(21.999) || !t.arrived(22)) {
            throw new AssertionError("arrived should become true at minute 22");
        }
    }

    private static void testPosition() {
        Trip t = trip(0);
        checkNear(0, t.position(0), "start");
        checkNear(0.5, t.position(2), "halfway along road 0");
        checkNear(1.5, t.position(5), "halfway along road 1");
        checkNear(3.5, t.position(9), "halfway along road 3");
    }

    private static void testBeforeStart() {
        checkNear(0, trip(5).position(1), "before leaving");
    }

    private static void testAfterArrival() {
        checkNear(4, trip(0).position(12), "at arrival");
        checkNear(4, trip(0).position(100), "long after arrival");
    }

    private static void testZeroMinuteRoad() {
        // At minute 6 roads 0 and 1 are done; road 2 takes 0 minutes, so the unit is
        // already at the start of road 3.
        checkNear(3, trip(0).position(6), "after the 0-minute road");
    }

    private static void testOnePlaceRoute() {
        Trip t = new Trip(new int[] { 2 }, roads(), 7);
        checkNear(0, t.total, "total");
        checkNear(0, t.position(7), "position");
        if (!t.arrived(7)) {
            throw new AssertionError("should arrive at once");
        }
    }

    private static void testRoadChangesLater() {
        Graph g = roads();
        Trip t = new Trip(new int[] { 0, 1, 2 }, g, 0);
        g.updateWeight(0, 1, 50);
        g.removeEdge(1, 2);
        checkNear(6, t.total, "total");
        checkNear(1.5, t.position(5), "position");
    }
}
