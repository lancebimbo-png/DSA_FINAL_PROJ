// Dispatcher.java: ties the three structures together.
//   Graph      : road network (routing with Dijkstra)
//   Heap       : queued incidents, most severe first (ties: earlier arrival first)
//   HashTable  : active incidents and all units, looked up by id
public class Dispatcher {

    public static class DispatchResult {
        public enum Kind {
            ASSIGNED, NO_INCIDENTS, NO_FREE_UNITS, NO_ROUTE
        }

        public final Kind kind;
        public final Incident incident; // null for NO_INCIDENTS
        public final Unit unit; // only for ASSIGNED
        public final long travelTime; // only for ASSIGNED
        public final int[] path; // unit location -> incident location, only for ASSIGNED

        DispatchResult(Kind kind, Incident incident, Unit unit, long travelTime, int[] path) {
            this.kind = kind;
            this.incident = incident;
            this.unit = unit;
            this.travelTime = travelTime;
            this.path = path;
        }
    }

    private final Graph graph;
    private final Heap<Incident> queue;
    private final HashTable<Incident> incidents = new HashTable<>();
    private final HashTable<Unit> units = new HashTable<>();
    private Unit[] free = new Unit[16]; // free units; removal is swap-with-last, O(1)
    private int freeCount = 0;
    private long nextArrival = 0;

    public Dispatcher(Graph graph) {
        this.graph = graph;
        // Higher severity first; equal severity: earlier arrival first.
        this.queue = new Heap<>((a, b) -> a.severity != b.severity
                ? Integer.compare(b.severity, a.severity)
                : Long.compare(a.arrival, b.arrival));
    }

    // ---------- units ----------

    public Unit addUnit(int id, String type, int location) {
        checkLocation(location);
        if (units.containsKey(id)) {
            throw new IllegalArgumentException("Unit id already exists: " + id);
        }
        Unit u = new Unit(id, type, location);
        units.put(id, u);
        addToFree(u);
        return u;
    }

    public Unit getUnit(int id) {
        return units.get(id);
    }

    public int freeUnitCount() {
        return freeCount;
    }

    // ---------- incidents ----------

    public Incident reportIncident(int id, int severity, int location) {
        checkLocation(location);
        checkSeverity(severity);
        if (incidents.containsKey(id)) {
            throw new IllegalArgumentException("Incident id already exists: " + id);
        }
        Incident inc = new Incident(id, severity, location, nextArrival++);
        incidents.put(id, inc);
        queue.insert(inc);
        return inc;
    }

    public Incident getIncident(int id) {
        return incidents.get(id);
    }

    public int queuedCount() {
        return queue.size();
    }

    public Incident peekNext() {
        return queue.isEmpty() ? null : queue.peek();
    }

    // Changes the severity of a QUEUED incident and fixes its place in the heap.
    public void changeSeverity(int id, int severity) {
        checkSeverity(severity);
        Incident inc = requireIncident(id);
        if (inc.status != Incident.Status.QUEUED) {
            throw new IllegalStateException("Incident " + id + " is not queued");
        }
        inc.severity = severity;
        queue.update(inc);
    }

    // Dispatches the most urgent queued incident to the nearest reachable free
    // unit.
    public DispatchResult dispatchNext() {
        if (queue.isEmpty()) {
            return new DispatchResult(DispatchResult.Kind.NO_INCIDENTS, null, null, 0, null);
        }
        if (freeCount == 0) {
            // Leave the incident queued; nobody can be sent yet.
            return new DispatchResult(DispatchResult.Kind.NO_FREE_UNITS, queue.peek(), null, 0, null);
        }

        Incident inc = queue.extractTop();
        Dijkstra.Result routes = Dijkstra.run(graph, inc.location); // one Dijkstra from the incident

        Unit best = null;
        long bestDist = Dijkstra.INF;
        for (int i = 0; i < freeCount; i++) { // then scan the free units
            Unit u = free[i];
            long d = routes.dist[u.location];
            if (d < bestDist) {
                best = u;
                bestDist = d;
            }
        }

        if (best == null) {
            inc.status = Incident.Status.UNREACHABLE; // no free unit can reach it
            return new DispatchResult(DispatchResult.Kind.NO_ROUTE, inc, null, 0, null);
        }

        removeFromFree(best);
        best.busy = true;
        inc.status = Incident.Status.ASSIGNED;
        inc.assignedUnit = best;

        int[] fromIncident = routes.pathTo(best.location); // incident -> unit
        int[] path = new int[fromIncident.length];
        for (int i = 0; i < path.length; i++) { // reverse it: unit -> incident
            path[i] = fromIncident[path.length - 1 - i];
        }
        return new DispatchResult(DispatchResult.Kind.ASSIGNED, inc, best, bestDist, path);
    }

    // Puts an UNREACHABLE incident back in the queue, for example after a road
    // reopens or a unit that can reach it becomes free. It keeps its original
    // arrival number, so it does not lose its place among equal severities.
    public void retryIncident(int id) {
        Incident inc = requireIncident(id);
        if (inc.status != Incident.Status.UNREACHABLE) {
            throw new IllegalStateException("Incident " + id + " is not unreachable");
        }
        inc.status = Incident.Status.QUEUED;
        queue.insert(inc);
    }

    // The unit finished the job: it is now free at the incident's location.
    public Unit completeIncident(int id) {
        Incident inc = requireIncident(id);
        if (inc.status != Incident.Status.ASSIGNED) {
            throw new IllegalStateException("Incident " + id + " is not assigned");
        }
        Unit u = inc.assignedUnit;
        u.location = inc.location;
        u.busy = false;
        addToFree(u);
        incidents.remove(id);
        return u;
    }

    // Cancels an incident in any state. An assigned unit is released where it is.
    public void cancelIncident(int id) {
        Incident inc = requireIncident(id);
        if (inc.status == Incident.Status.QUEUED) {
            queue.remove(inc);
        } else if (inc.status == Incident.Status.ASSIGNED) {
            Unit u = inc.assignedUnit;
            u.busy = false;
            addToFree(u);
        }
        incidents.remove(id);
    }

    // ---------- roads ----------

    public boolean updateRoad(int u, int v, int minutes) {
        return graph.updateWeight(u, v, minutes);
    }

    public boolean closeRoad(int u, int v) {
        return graph.removeEdge(u, v);
    }

    public boolean openRoad(int u, int v, int minutes) {
        return graph.addEdge(u, v, minutes);
    }

    // ---------- helpers ----------

    private void addToFree(Unit u) {
        if (freeCount == free.length) {
            Unit[] bigger = new Unit[free.length * 2];
            for (int i = 0; i < freeCount; i++) {
                bigger[i] = free[i];
            }
            free = bigger;
        }
        free[freeCount] = u;
        u.freeIndex = freeCount;
        freeCount++;
    }

    private void removeFromFree(Unit u) {
        int i = u.freeIndex;
        Unit last = free[freeCount - 1];
        free[i] = last; // move the last unit into the hole
        last.freeIndex = i;
        free[freeCount - 1] = null;
        freeCount--;
        u.freeIndex = -1;
    }

    private Incident requireIncident(int id) {
        Incident inc = incidents.get(id);
        if (inc == null) {
            throw new IllegalArgumentException("No such incident: " + id);
        }
        return inc;
    }

    private void checkLocation(int location) {
        if (location < 0 || location >= graph.vertexCount()) {
            throw new IllegalArgumentException("Location out of range: " + location);
        }
    }

    private void checkSeverity(int severity) {
        if (severity < 1 || severity > 5) {
            throw new IllegalArgumentException("Severity must be 1-5: " + severity);
        }
    }
}