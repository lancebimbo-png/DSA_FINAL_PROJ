// Main.java: scripted demo of the dispatch engine on a small town map.
public class Main {

    static final String[] PLACE = {
            "Town Hall", "Public Market", "District Hospital", "Central School", "Bus Terminal",
            "Fire Station", "Riverside", "Hillcrest", "Port Area", "Farview"
    };

    public static void main(String[] args) {
        Graph town = new Graph(PLACE.length);
        road(town, 0, 1, 3);
        road(town, 0, 2, 4);
        road(town, 0, 3, 2);
        road(town, 1, 4, 5);
        road(town, 2, 3, 5);
        road(town, 2, 5, 6);
        road(town, 3, 4, 3);
        road(town, 3, 6, 6);
        road(town, 4, 8, 4);
        road(town, 5, 7, 5);
        road(town, 6, 7, 2);
        road(town, 6, 8, 7);
        road(town, 7, 9, 8); // the only road to Farview

        Dispatcher d = new Dispatcher(town);

        heading("Units on duty");
        d.addUnit(1, "Ambulance", 2);
        d.addUnit(2, "Fire truck", 5);
        d.addUnit(3, "Ambulance", 4);
        System.out.println("3 units free: Ambulance #1 at " + PLACE[2] + ", Fire truck #2 at "
                + PLACE[5] + ", Ambulance #3 at " + PLACE[4]);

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

        heading("Bridge to Farview closes (" + PLACE[7] + " - " + PLACE[9] + ")");
        d.closeRoad(7, 9);

        heading("Dispatch 3: Farview is cut off");
        show(d.dispatchNext());

        heading("Incident #102 is finished; its unit is free again at " + PLACE[6]);
        Unit freed = d.completeIncident(102);
        System.out.println(freed.type + " #" + freed.id + " is free at " + PLACE[freed.location]
                + ". Free units: " + d.freeUnitCount());

        heading("Flooding: " + PLACE[6] + " - " + PLACE[8] + " now takes 15 min (was 7)");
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

    static void road(Graph g, int u, int v, int minutes) {
        g.addEdge(u, v, minutes);
    }

    static void report(Dispatcher d, int id, int severity, int location) {
        d.reportIncident(id, severity, location);
        System.out.println("#" + id + " severity " + severity + " at " + PLACE[location]);
    }

    static void heading(String text) {
        System.out.println();
        System.out.println("== " + text + " ==");
    }

    static void show(Dispatcher.DispatchResult r) {
        switch (r.kind) {
            case ASSIGNED: {
                StringBuilder route = new StringBuilder();
                for (int i = 0; i < r.path.length; i++) {
                    if (i > 0) {
                        route.append(" -> ");
                    }
                    route.append(PLACE[r.path[i]]);
                }
                System.out.println("Incident #" + r.incident.id + " (severity " + r.incident.severity
                        + ", " + PLACE[r.incident.location] + "): sent " + r.unit.type + " #" + r.unit.id);
                System.out.println("  Route: " + route + "  (" + r.travelTime + " min)");
                break;
            }
            case NO_ROUTE:
                System.out.println("Incident #" + r.incident.id + " at " + PLACE[r.incident.location]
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