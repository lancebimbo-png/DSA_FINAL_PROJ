// Demo.java: scripted demo of the dispatch engine on the example town.
public class Demo {

    public static void main(String[] args) {
        Dispatcher d = new Dispatcher(Town.buildGraph());

        heading("Units on duty");
        Town.addUnits(d);
        System.out.println("3 units free: Ambulance #1 at " + Town.PLACE[2] + ", Fire truck #2 at "
                + Town.PLACE[5] + ", Ambulance #3 at " + Town.PLACE[4]);

        heading("Incidents reported");
        report(d, 101, 2, 1);
        report(d, 102, 5, 6);
        report(d, 103, 4, 9);
        report(d, 104, 3, 8);
        System.out.println("Queued: " + d.queuedCount() + ", next up: #" + d.peekNext().id);

        heading("Dispatch 1 (most severe first)");
        show(d.dispatchNext());

        heading("Incident #101 gets worse: severity 2 -> 4");
        d.changeSeverity(101, 4);
        System.out.println("Next up is now #" + d.peekNext().id
                + " (severity 4, arrived before #103, so it wins the tie)");

        heading("Dispatch 2");
        show(d.dispatchNext());

        heading("Bridge to Farview closes (" + Town.PLACE[7] + " - " + Town.PLACE[9] + ")");
        d.closeRoad(7, 9);

        heading("Dispatch 3: Farview is cut off");
        show(d.dispatchNext());

        heading("Incident #102 is finished; its unit is free again at " + Town.PLACE[6]);
        Unit freed = d.completeIncident(102);
        System.out.println(freed.type + " #" + freed.id + " is free at " + Town.PLACE[freed.location]
                + ". Free units: " + d.freeUnitCount());

        heading("Flooding: " + Town.PLACE[6] + " - " + Town.PLACE[8] + " now takes 15 min (was 7)");
        d.updateRoad(6, 8, 15);

        heading("Dispatch 4 (the nearby fire truck is no longer the fastest)");
        show(d.dispatchNext());

        heading("Dispatch 5 (nothing left to send?)");
        show(d.dispatchNext());

        heading("Bridge to Farview reopens; incident #103 is put back in the queue");
        d.openRoad(7, 9, 8);
        d.retryIncident(103);
        System.out.println("Queued: " + d.queuedCount() + ", next up: #" + d.peekNext().id);

        heading("Dispatch 6: Farview can be reached again");
        show(d.dispatchNext());

        heading("Lookup by id (hash table)");
        Incident i103 = d.getIncident(103);
        System.out.println("Incident #103 status: " + i103.status);
        Incident i102 = d.getIncident(102);
        System.out.println("Incident #102 (completed) in table? " + (i102 != null));
    }

    static void report(Dispatcher d, int id, int severity, int location) {
        d.reportIncident(id, severity, location);
        System.out.println("#" + id + " severity " + severity + " at " + Town.PLACE[location]);
    }

    static void heading(String text) {
        System.out.println();
        System.out.println("== " + text + " ==");
    }

    // Prints the outcome of one dispatch. The console menu uses this too.
    static void show(Dispatcher.DispatchResult r) {
        switch (r.kind) {
            case ASSIGNED:
                System.out.println("Incident #" + r.incident.id + " (severity " + r.incident.severity
                        + ", " + Town.PLACE[r.incident.location] + "): sent " + r.unit.type + " #" + r.unit.id);
                System.out.println("  Route: " + Town.routeText(r.path) + "  (" + r.travelTime + " min)");
                break;
            case NO_ROUTE:
                System.out.println("Incident #" + r.incident.id + " at " + Town.PLACE[r.incident.location]
                        + ": NO ROUTE from any free unit (marked " + r.incident.status + ")");
                break;
            case NO_FREE_UNITS:
                System.out.println("Incident #" + r.incident.id + " waiting: no free units");
                break;
            case NO_INCIDENTS:
                System.out.println("No queued incidents");
                break;
        }
    }
}
