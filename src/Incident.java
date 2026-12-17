// Incident.java: one emergency request. Lives in the Dispatcher's heap (by severity)
// and in its hash table (by id).
public class Incident implements HeapItem {

    public enum Status {
        QUEUED, ASSIGNED, UNREACHABLE
    }

    final int id;
    int severity; // 1 (minor) .. 5 (critical); can change while QUEUED
    final int location; // vertex where it happened
    final long arrival; // arrival order, used to break severity ties (earlier first)
    Status status = Status.QUEUED;
    Unit assignedUnit = null;
    private int heapIndex = -1; // -1 means "not in the heap"

    Incident(int id, int severity, int location, long arrival) {
        this.id = id;
        this.severity = severity;
        this.location = location;
        this.arrival = arrival;
    }

    @Override
    public int getHeapIndex() {
        return heapIndex;
    }

    @Override
    public void setHeapIndex(int i) {
        heapIndex = i;
    }
}