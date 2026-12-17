import java.util.Random;

// DispatcherTest.java: adversarial tests for Dispatcher (plain Java, no JUnit).
// The fuzz test compares Dispatcher with a slow, simple model that uses only
// arrays and Floyd-Warshall, so the two share no routing or queue code.
public class DispatcherTest {

    @FunctionalInterface
    private interface Test {
        void run();
    }

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        run("empty dispatcher: NO_INCIDENTS", DispatcherTest::testEmpty);
        run("no free units: incident stays queued", DispatcherTest::testNoFreeUnits);
        run("most severe incident goes first", DispatcherTest::testSeverityOrder);
        run("equal severity: earlier arrival goes first", DispatcherTest::testArrivalTie);
        run("nearest unit by travel time, not by number of roads", DispatcherTest::testNearestUnit);
        run("route runs from the unit to the incident", DispatcherTest::testRouteDirection);
        run("unit already at the incident: time 0, one-place route", DispatcherTest::testUnitAtScene);
        run("no route: marked UNREACHABLE and no unit is used", DispatcherTest::testNoRoute);
        run("unreachable incident does not block the next one", DispatcherTest::testNoRouteDoesNotBlock);
        run("retry after the road reopens", DispatcherTest::testRetryAfterRoadOpens);
        run("retry keeps the original arrival order", DispatcherTest::testRetryKeepsArrival);
        run("retry rejected unless UNREACHABLE", DispatcherTest::testRetryWrongState);
        run("changeSeverity up and down reorders the queue", DispatcherTest::testChangeSeverity);
        run("changeSeverity rejected unless QUEUED", DispatcherTest::testChangeSeverityWrongState);
        run("complete: unit is free at the incident location", DispatcherTest::testComplete);
        run("complete rejected unless ASSIGNED", DispatcherTest::testCompleteWrongState);
        run("cancel a queued incident", DispatcherTest::testCancelQueued);
        run("cancel an assigned incident releases the unit in place", DispatcherTest::testCancelAssigned);
        run("cancel an unreachable incident", DispatcherTest::testCancelUnreachable);
        run("road update changes which unit is chosen", DispatcherTest::testRoadUpdate);
        run("duplicate ids rejected, originals unchanged", DispatcherTest::testDuplicateIds);
        run("bad severity, location and unknown id rejected", DispatcherTest::testBadInput);
        run("free-unit array grows past 16 and stays consistent", DispatcherTest::testManyUnits);
        run("fuzz: 300 random scenarios vs Floyd-Warshall model", DispatcherTest::testFuzz);

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ---------- test helpers ----------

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

    private static void checkEq(long expected, long actual, String what) {
        check(expected == actual, what + ": expected " + expected + " but was " + actual);
    }

    // Passes only if the action throws exactly the expected exception type.
    private static void checkThrows(Class<?> expected, Test action, String what) {
        try {
            action.run();
        } catch (RuntimeException e) {
            check(e.getClass() == expected, what + ": wrong exception " + e);
            return;
        }
        throw new AssertionError(what + ": expected " + expected.getSimpleName());
    }

    private static void checkKind(Dispatcher.DispatchResult.Kind expected, Dispatcher.DispatchResult r) {
        check(r.kind == expected, "expected " + expected + " but was " + r.kind);
    }

    private static void checkAssigned(Dispatcher.DispatchResult r, int incident, int unit, long time) {
        checkKind(Dispatcher.DispatchResult.Kind.ASSIGNED, r);
        checkEq(incident, r.incident.id, "incident id");
        checkEq(unit, r.unit.id, "unit id");
        checkEq(time, r.travelTime, "travel time");
    }

    // A straight road 0 - 1 - 2 - ... where every road takes `minutes`.
    private static Graph line(int n, int minutes) {
        Graph g = new Graph(n);
        for (int i = 0; i + 1 < n; i++) {
            g.addEdge(i, i + 1, minutes);
        }
        return g;
    }

    // ---------- dispatching ----------

    private static void testEmpty() {
        Dispatcher d = new Dispatcher(line(2, 1));
        d.addUnit(1, "Ambulance", 0);
        checkKind(Dispatcher.DispatchResult.Kind.NO_INCIDENTS, d.dispatchNext());
        check(d.peekNext() == null, "peekNext should be null");
        checkEq(1, d.freeUnitCount(), "free units");
    }

    private static void testNoFreeUnits() {
        Dispatcher d = new Dispatcher(line(2, 1));
        d.reportIncident(10, 3, 0);
        Dispatcher.DispatchResult r = d.dispatchNext();
        checkKind(Dispatcher.DispatchResult.Kind.NO_FREE_UNITS, r);
        checkEq(10, r.incident.id, "waiting incident");
        checkEq(1, d.queuedCount(), "queued");
        d.addUnit(1, "Ambulance", 1);
        checkAssigned(d.dispatchNext(), 10, 1, 1);
    }

    private static void testSeverityOrder() {
        Dispatcher d = new Dispatcher(line(2, 1));
        int[] severity = { 2, 5, 1, 4, 3 };
        for (int i = 0; i < 5; i++) {
            d.addUnit(i, "Unit", 0);
            d.reportIncident(i, severity[i], 1);
        }
        for (int expected = 5; expected >= 1; expected--) {
            checkEq(expected, d.dispatchNext().incident.severity, "severity");
        }
    }

    private static void testArrivalTie() {
        Dispatcher d = new Dispatcher(line(2, 1));
        int[] ids = { 50, 7, 99, 1 }; // ids are deliberately not in arrival order
        for (int id : ids) {
            d.addUnit(id, "Unit", 0);
            d.reportIncident(id, 3, 1);
        }
        for (int id : ids) {
            checkEq(id, d.dispatchNext().incident.id, "arrival order");
        }
    }

    private static void testNearestUnit() {
        Graph g = new Graph(4);
        g.addEdge(0, 1, 10); // one road, 10 minutes
        g.addEdge(0, 2, 2); // two roads, 4 minutes in total
        g.addEdge(2, 3, 2);
        Dispatcher d = new Dispatcher(g);
        d.addUnit(1, "One road away", 1);
        d.addUnit(2, "Two roads away", 3);
        d.reportIncident(10, 3, 0);
        checkAssigned(d.dispatchNext(), 10, 2, 4);
    }

    private static void testRouteDirection() {
        Dispatcher d = new Dispatcher(line(4, 2));
        d.addUnit(1, "Ambulance", 3);
        d.reportIncident(10, 3, 0);
        Dispatcher.DispatchResult r = d.dispatchNext();
        checkAssigned(r, 10, 1, 6);
        checkEq(4, r.path.length, "path length");
        for (int i = 0; i < 4; i++) {
            checkEq(3 - i, r.path[i], "path[" + i + "]");
        }
    }

    private static void testUnitAtScene() {
        Dispatcher d = new Dispatcher(line(3, 5));
        d.addUnit(1, "Far", 0);
        d.addUnit(2, "At scene", 2);
        d.reportIncident(10, 3, 2);
        Dispatcher.DispatchResult r = d.dispatchNext();
        checkAssigned(r, 10, 2, 0);
        checkEq(1, r.path.length, "path length");
        checkEq(2, r.path[0], "path[0]");
    }

    // ---------- no route and retry ----------

    private static void testNoRoute() {
        Dispatcher d = new Dispatcher(new Graph(2)); // no roads at all
        d.addUnit(1, "Ambulance", 0);
        d.reportIncident(10, 3, 1);
        Dispatcher.DispatchResult r = d.dispatchNext();
        checkKind(Dispatcher.DispatchResult.Kind.NO_ROUTE, r);
        check(r.unit == null && r.path == null, "no unit or path expected");
        check(d.getIncident(10).status == Incident.Status.UNREACHABLE, "status");
        checkEq(1, d.freeUnitCount(), "free units");
        checkEq(0, d.queuedCount(), "queued");
    }

    private static void testNoRouteDoesNotBlock() {
        Graph g = new Graph(3);
        g.addEdge(0, 1, 4);
        Dispatcher d = new Dispatcher(g);
        d.addUnit(1, "Ambulance", 0);
        d.reportIncident(10, 5, 2); // cut off
        d.reportIncident(11, 1, 1);
        checkKind(Dispatcher.DispatchResult.Kind.NO_ROUTE, d.dispatchNext());
        checkAssigned(d.dispatchNext(), 11, 1, 4);
    }

    private static void testRetryAfterRoadOpens() {
        Dispatcher d = new Dispatcher(line(2, 3));
        d.addUnit(1, "Ambulance", 0);
        d.reportIncident(10, 3, 1);
        check(d.closeRoad(0, 1), "road should close");
        checkKind(Dispatcher.DispatchResult.Kind.NO_ROUTE, d.dispatchNext());
        check(d.openRoad(0, 1, 8), "road should open");
        d.retryIncident(10);
        check(d.getIncident(10).status == Incident.Status.QUEUED, "status");
        checkAssigned(d.dispatchNext(), 10, 1, 8);
    }

    private static void testRetryKeepsArrival() {
        Dispatcher d = new Dispatcher(new Graph(2));
        d.addUnit(1, "Ambulance", 0);
        d.reportIncident(10, 3, 1);
        d.dispatchNext(); // #10 becomes UNREACHABLE
        d.reportIncident(11, 3, 1); // same severity, arrived later
        d.retryIncident(10);
        checkEq(10, d.peekNext().id, "next up");
    }

    private static void testRetryWrongState() {
        Dispatcher d = new Dispatcher(line(2, 1));
        d.addUnit(1, "Ambulance", 0);
        d.reportIncident(10, 3, 1);
        checkThrows(IllegalStateException.class, () -> d.retryIncident(10), "retry while QUEUED");
        checkEq(1, d.queuedCount(), "queued");
        d.dispatchNext();
        checkThrows(IllegalStateException.class, () -> d.retryIncident(10), "retry while ASSIGNED");
        checkThrows(IllegalArgumentException.class, () -> d.retryIncident(99), "retry unknown id");
    }

    // ---------- changing, completing, cancelling ----------

    private static void testChangeSeverity() {
        Dispatcher d = new Dispatcher(line(2, 1));
        d.reportIncident(10, 4, 0);
        d.reportIncident(11, 3, 0);
        d.reportIncident(12, 2, 0);
        d.changeSeverity(12, 5);
        checkEq(12, d.peekNext().id, "after raising #12");
        d.changeSeverity(12, 1);
        checkEq(10, d.peekNext().id, "after lowering #12");
        d.changeSeverity(11, 4);
        checkEq(10, d.peekNext().id, "tie goes to the earlier arrival");
    }

    private static void testChangeSeverityWrongState() {
        Dispatcher d = new Dispatcher(line(2, 1));
        d.addUnit(1, "Ambulance", 0);
        d.reportIncident(10, 3, 1);
        d.dispatchNext();
        checkThrows(IllegalStateException.class, () -> d.changeSeverity(10, 5), "change while ASSIGNED");
        checkEq(3, d.getIncident(10).severity, "severity");
    }

    private static void testComplete() {
        Dispatcher d = new Dispatcher(line(3, 1));
        d.addUnit(1, "Ambulance", 0);
        d.reportIncident(10, 3, 2);
        d.dispatchNext();
        check(d.getUnit(1).busy, "unit should be busy");
        checkEq(0, d.freeUnitCount(), "free units while busy");
        Unit u = d.completeIncident(10);
        checkEq(1, u.id, "unit id");
        checkEq(2, u.location, "unit location");
        check(!u.busy, "unit should be free");
        checkEq(1, d.freeUnitCount(), "free units");
        check(d.getIncident(10) == null, "incident should be gone");
        d.reportIncident(11, 3, 2);
        checkAssigned(d.dispatchNext(), 11, 1, 0); // it starts from its new location
    }

    private static void testCompleteWrongState() {
        Dispatcher d = new Dispatcher(line(2, 1));
        d.addUnit(1, "Ambulance", 0);
        d.reportIncident(10, 3, 1);
        checkThrows(IllegalStateException.class, () -> d.completeIncident(10), "complete while QUEUED");
        d.dispatchNext();
        d.completeIncident(10);
        checkThrows(IllegalArgumentException.class, () -> d.completeIncident(10), "complete twice");
        checkEq(1, d.freeUnitCount(), "free units");
    }

    private static void testCancelQueued() {
        Dispatcher d = new Dispatcher(line(2, 1));
        d.reportIncident(10, 5, 0);
        d.reportIncident(11, 3, 0);
        d.reportIncident(12, 4, 0);
        d.cancelIncident(10);
        checkEq(2, d.queuedCount(), "queued");
        checkEq(12, d.peekNext().id, "next up");
        check(d.getIncident(10) == null, "incident should be gone");
        d.reportIncident(10, 1, 0); // the id can be used again
    }

    private static void testCancelAssigned() {
        Dispatcher d = new Dispatcher(line(3, 1));
        d.addUnit(1, "Ambulance", 0);
        d.reportIncident(10, 3, 2);
        d.dispatchNext();
        d.cancelIncident(10);
        checkEq(1, d.freeUnitCount(), "free units");
        checkEq(0, d.getUnit(1).location, "unit location");
        check(!d.getUnit(1).busy, "unit should be free");
    }

    private static void testCancelUnreachable() {
        Dispatcher d = new Dispatcher(new Graph(2));
        d.addUnit(1, "Ambulance", 0);
        d.reportIncident(10, 3, 1);
        d.dispatchNext();
        d.cancelIncident(10);
        check(d.getIncident(10) == null, "incident should be gone");
        checkEq(1, d.freeUnitCount(), "free units");
    }

    private static void testRoadUpdate() {
        Dispatcher d = new Dispatcher(line(3, 5));
        d.addUnit(1, "Left", 0);
        d.addUnit(2, "Right", 2);
        check(d.updateRoad(0, 1, 9), "road should exist");
        d.reportIncident(10, 3, 1);
        checkAssigned(d.dispatchNext(), 10, 2, 5);
    }

    // ---------- bad input ----------

    private static void testDuplicateIds() {
        Dispatcher d = new Dispatcher(line(2, 1));
        d.addUnit(1, "Ambulance", 0);
        d.reportIncident(1, 3, 0); // a unit and an incident may share an id
        checkThrows(IllegalArgumentException.class, () -> d.addUnit(1, "Copy", 1), "duplicate unit");
        checkThrows(IllegalArgumentException.class, () -> d.reportIncident(1, 5, 1), "duplicate incident");
        checkEq(1, d.freeUnitCount(), "free units");
        checkEq(1, d.queuedCount(), "queued");
        checkEq(3, d.getIncident(1).severity, "severity");
    }

    private static void testBadInput() {
        Dispatcher d = new Dispatcher(line(2, 1));
        Class<?> bad = IllegalArgumentException.class;
        checkThrows(bad, () -> d.reportIncident(1, 0, 0), "severity 0");
        checkThrows(bad, () -> d.reportIncident(1, 6, 0), "severity 6");
        checkThrows(bad, () -> d.reportIncident(1, 3, -1), "location -1");
        checkThrows(bad, () -> d.reportIncident(1, 3, 2), "location 2");
        checkThrows(bad, () -> d.addUnit(1, "Ambulance", 2), "unit location 2");
        checkThrows(bad, () -> d.changeSeverity(9, 3), "unknown incident");
        checkThrows(bad, () -> d.cancelIncident(9), "cancel unknown incident");
        checkThrows(bad, () -> d.updateRoad(0, 1, -1), "negative road time");
        checkEq(0, d.queuedCount(), "queued");
        checkEq(0, d.freeUnitCount(), "free units");
    }

    private static void testManyUnits() {
        int n = 40;
        Dispatcher d = new Dispatcher(line(n, 1));
        for (int i = 0; i < n; i++) {
            d.addUnit(i, "Unit", i);
        }
        // Each incident is at a unit's own location, so units leave from all over the array.
        for (int k = 0; k < n; k++) {
            int place = (k * 7) % n; // 7 and 40 share no factor, so every place comes up once
            d.reportIncident(k, 3, place);
            checkAssigned(d.dispatchNext(), k, place, 0);
            checkEq(n - 1 - k, d.freeUnitCount(), "free units");
        }
        for (int k = 0; k < n; k++) {
            d.completeIncident(k);
        }
        checkEq(n, d.freeUnitCount(), "free units at the end");
    }

    // ---------- fuzz test against a simple model ----------

    private static final long NO_ROAD = Long.MAX_VALUE;
    private static final int GONE = 0, QUEUED = 1, ASSIGNED = 2, UNREACHABLE = 3;

    // Model of the whole system in plain arrays. Incident ids are 0, 1, 2, ... in
    // arrival order, so "earlier arrival" in the model is just "smaller id".
    private static class Model {
        final long[][] road;
        final int[] unitPlace;
        final boolean[] unitBusy;
        final int[] severity;
        final int[] place;
        final int[] state;
        final int[] unitOf;
        int incidentCount = 0;

        Model(int places, int units, int maxIncidents) {
            road = new long[places][places];
            for (long[] row : road) {
                for (int j = 0; j < places; j++) {
                    row[j] = NO_ROAD;
                }
            }
            unitPlace = new int[units];
            unitBusy = new boolean[units];
            severity = new int[maxIncidents];
            place = new int[maxIncidents];
            state = new int[maxIncidents];
            unitOf = new int[maxIncidents];
        }

        // Floyd-Warshall: all shortest distances, from scratch every time.
        long[][] distances() {
            int n = road.length;
            long[][] dist = new long[n][n];
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    dist[i][j] = i == j ? 0 : road[i][j];
                }
            }
            for (int k = 0; k < n; k++) {
                for (int i = 0; i < n; i++) {
                    for (int j = 0; j < n; j++) {
                        if (dist[i][k] != NO_ROAD && dist[k][j] != NO_ROAD
                                && dist[i][k] + dist[k][j] < dist[i][j]) {
                            dist[i][j] = dist[i][k] + dist[k][j];
                        }
                    }
                }
            }
            return dist;
        }

        // Most severe queued incident, smallest id on ties; -1 if none.
        int next() {
            int best = -1;
            for (int i = 0; i < incidentCount; i++) {
                if (state[i] == QUEUED && (best == -1 || severity[i] > severity[best])) {
                    best = i;
                }
            }
            return best;
        }

        int freeUnits() {
            int count = 0;
            for (boolean busy : unitBusy) {
                if (!busy) {
                    count++;
                }
            }
            return count;
        }

        int countState(int wanted) {
            int count = 0;
            for (int i = 0; i < incidentCount; i++) {
                if (state[i] == wanted) {
                    count++;
                }
            }
            return count;
        }
    }

    private static void testFuzz() {
        Random rnd = new Random(211);
        int assigned = 0;
        int noRoute = 0;
        int retried = 0;
        for (int round = 0; round < 300; round++) {
            int places = 2 + rnd.nextInt(9);
            int units = 1 + rnd.nextInt(20);
            int steps = 150;
            Model m = new Model(places, units, steps);
            Dispatcher d = new Dispatcher(new Graph(places));
            for (int u = 0; u < units; u++) {
                m.unitPlace[u] = rnd.nextInt(places);
                d.addUnit(u, "Unit", m.unitPlace[u]);
            }

            for (int step = 0; step < steps; step++) {
                String at = "round " + round + " step " + step;
                int op = rnd.nextInt(100);
                if (op < 25) {
                    fuzzRoad(d, m, rnd, at);
                } else if (op < 50) {
                    int id = m.incidentCount++;
                    m.severity[id] = 1 + rnd.nextInt(5);
                    m.place[id] = rnd.nextInt(places);
                    m.state[id] = QUEUED;
                    d.reportIncident(id, m.severity[id], m.place[id]);
                } else if (op < 75) {
                    Dispatcher.DispatchResult.Kind kind = fuzzDispatch(d, m, at);
                    if (kind == Dispatcher.DispatchResult.Kind.ASSIGNED) {
                        assigned++;
                    } else if (kind == Dispatcher.DispatchResult.Kind.NO_ROUTE) {
                        noRoute++;
                    }
                } else if (m.incidentCount > 0) {
                    if (fuzzIncident(d, m, rnd)) {
                        retried++;
                    }
                }
                checkSame(d, m, at);
            }
        }
        // Guard against a fuzz test that silently never reaches the interesting cases.
        check(assigned > 1000 && noRoute > 100 && retried > 50, "too few cases: assigned " + assigned
                + ", no route " + noRoute + ", retried " + retried);
    }

    // Opens, updates or closes one random road in both the dispatcher and the model.
    private static void fuzzRoad(Dispatcher d, Model m, Random rnd, String at) {
        int a = rnd.nextInt(m.road.length);
        int b = rnd.nextInt(m.road.length);
        if (a == b) {
            return;
        }
        boolean exists = m.road[a][b] != NO_ROAD;
        int minutes = rnd.nextInt(10); // 0 is allowed
        int action = rnd.nextInt(3);
        if (action == 0) {
            check(d.openRoad(a, b, minutes) == !exists, at + ": openRoad result");
            if (!exists) {
                m.road[a][b] = m.road[b][a] = minutes;
            }
        } else if (action == 1) {
            check(d.updateRoad(a, b, minutes) == exists, at + ": updateRoad result");
            if (exists) {
                m.road[a][b] = m.road[b][a] = minutes;
            }
        } else {
            check(d.closeRoad(a, b) == exists, at + ": closeRoad result");
            m.road[a][b] = m.road[b][a] = NO_ROAD;
        }
    }

    // Applies one random action that is valid for a random incident's state.
    // Returns true if the action was a retry.
    private static boolean fuzzIncident(Dispatcher d, Model m, Random rnd) {
        int id = rnd.nextInt(m.incidentCount);
        boolean cancel = rnd.nextInt(4) == 0;
        if (m.state[id] == GONE) {
            return false;
        }
        if (cancel) {
            d.cancelIncident(id);
            if (m.state[id] == ASSIGNED) {
                m.unitBusy[m.unitOf[id]] = false; // released where it was
            }
            m.state[id] = GONE;
        } else if (m.state[id] == QUEUED) {
            m.severity[id] = 1 + rnd.nextInt(5);
            d.changeSeverity(id, m.severity[id]);
        } else if (m.state[id] == ASSIGNED) {
            d.completeIncident(id);
            m.unitBusy[m.unitOf[id]] = false;
            m.unitPlace[m.unitOf[id]] = m.place[id];
            m.state[id] = GONE;
        } else {
            d.retryIncident(id);
            m.state[id] = QUEUED;
            return true;
        }
        return false;
    }

    // Dispatches once and checks every part of the answer against the model.
    private static Dispatcher.DispatchResult.Kind fuzzDispatch(Dispatcher d, Model m, String at) {
        int expected = m.next();
        int free = m.freeUnits();
        Dispatcher.DispatchResult r = d.dispatchNext();
        if (expected == -1) {
            checkKind(Dispatcher.DispatchResult.Kind.NO_INCIDENTS, r);
            return r.kind;
        }
        checkEq(expected, r.incident.id, at + ": incident");
        if (free == 0) {
            checkKind(Dispatcher.DispatchResult.Kind.NO_FREE_UNITS, r);
            return r.kind;
        }

        long[][] dist = m.distances();
        long best = NO_ROAD;
        for (int u = 0; u < m.unitPlace.length; u++) {
            if (!m.unitBusy[u]) {
                best = Math.min(best, dist[m.unitPlace[u]][m.place[expected]]);
            }
        }
        if (best == NO_ROAD) {
            checkKind(Dispatcher.DispatchResult.Kind.NO_ROUTE, r);
            m.state[expected] = UNREACHABLE;
            return r.kind;
        }

        // Several units can be equally near, so check the distance, not which unit it is.
        checkKind(Dispatcher.DispatchResult.Kind.ASSIGNED, r);
        int unit = r.unit.id;
        check(!m.unitBusy[unit], at + ": a busy unit was sent");
        checkEq(best, r.travelTime, at + ": travel time");
        checkEq(best, dist[m.unitPlace[unit]][m.place[expected]], at + ": chosen unit's distance");

        // The route must start at the unit, end at the incident, and use real roads.
        checkEq(m.unitPlace[unit], r.path[0], at + ": route start");
        checkEq(m.place[expected], r.path[r.path.length - 1], at + ": route end");
        long total = 0;
        for (int i = 0; i + 1 < r.path.length; i++) {
            long w = m.road[r.path[i]][r.path[i + 1]];
            check(w != NO_ROAD, at + ": route uses a road that does not exist");
            total += w;
        }
        checkEq(best, total, at + ": route length");

        m.unitBusy[unit] = true;
        m.unitOf[expected] = unit;
        m.state[expected] = ASSIGNED;
        return r.kind;
    }

    // Counts, next incident, and every lookup by id must agree with the model.
    private static void checkSame(Dispatcher d, Model m, String at) {
        checkEq(m.countState(QUEUED), d.queuedCount(), at + ": queued");
        checkEq(m.freeUnits(), d.freeUnitCount(), at + ": free units");
        int next = m.next();
        check(next == -1 ? d.peekNext() == null : d.peekNext().id == next, at + ": peekNext");
        for (int i = 0; i < m.incidentCount; i++) {
            Incident inc = d.getIncident(i);
            check((inc == null) == (m.state[i] == GONE), at + ": lookup of incident " + i);
            if (inc != null) {
                checkEq(m.severity[i], inc.severity, at + ": severity of " + i);
                checkEq(m.state[i], inc.status.ordinal() + 1, at + ": status of " + i);
            }
        }
        for (int u = 0; u < m.unitPlace.length; u++) {
            checkEq(m.unitPlace[u], d.getUnit(u).location, at + ": location of unit " + u);
            check(d.getUnit(u).busy == m.unitBusy[u], at + ": busy flag of unit " + u);
        }
    }
}
