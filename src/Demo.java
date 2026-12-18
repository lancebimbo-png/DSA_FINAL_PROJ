// Demo.java: scripted demo of the dispatch engine on the Digos City map.
public class Demo {

    public static void main(String[] args) {
        Graph digos = Town.buildGraph();
        Dispatcher d = new Dispatcher(digos);
        int kapatagan = Town.place("Kapatagan");
        int dulangan = Town.place("Dulangan");
        int goma = Town.place("Goma");
        int matti = Town.place("Matti");
        int igpit = Town.place("Igpit");

        heading("Units on duty");
        Town.addUnits(d);
        for (int id = 1; id <= Town.UNIT_COUNT; id++) {
            Unit u = d.getUnit(id);
            System.out.println(u.type + " #" + id + " at " + Town.PLACE[u.location]);
        }

        heading("Incidents reported");
        report(d, 101, 2, Town.place("Cogon"));
        report(d, 102, 5, matti);
        report(d, 103, 4, kapatagan);
        report(d, 104, 3, igpit);
        System.out.println("Queued: " + d.queuedCount() + ", next up: #" + d.peekNext().id);

        heading("Dispatch 1 (most severe first)");
        show(d.dispatchNext());

        heading("Incident #101 gets worse: severity 2 -> 4");
        d.changeSeverity(101, 4);
        System.out.println("Next up is now #" + d.peekNext().id
                + " (severity 4, reported before #103, so it wins the tie)");

        heading("Dispatch 2");
        show(d.dispatchNext());

        heading("Landslide: both roads into Kapatagan close (from Dulangan and from Goma)");
        int minutesToDulangan = digos.getWeight(kapatagan, dulangan); // saved for reopening
        int minutesToGoma = digos.getWeight(kapatagan, goma);
        d.closeRoad(kapatagan, dulangan);
        d.closeRoad(kapatagan, goma);

        heading("Dispatch 3: Kapatagan is cut off");
        show(d.dispatchNext());

        heading("Incident #102 is finished; its unit is free again at " + Town.PLACE[matti]);
        Unit freed = d.completeIncident(102);
        System.out.println(freed.type + " #" + freed.id + " is free at " + Town.PLACE[freed.location]
                + ". Free units: " + d.freeUnitCount());

        int oldMinutes = digos.getWeight(matti, igpit);
        heading("Flooding: Matti - Igpit now takes 20 min (was " + oldMinutes + ")");
        d.updateRoad(matti, igpit, 20);

        heading("Dispatch 4 (the flooded road is avoided)");
        show(d.dispatchNext());

        heading("Dispatch 5 (nothing left to send?)");
        show(d.dispatchNext());

        heading("Roads to Kapatagan reopen; incident #103 is put back in the queue");
        d.openRoad(kapatagan, dulangan, minutesToDulangan);
        d.openRoad(kapatagan, goma, minutesToGoma);
        d.retryIncident(103);
        System.out.println("Queued: " + d.queuedCount() + ", next up: #" + d.peekNext().id);

        heading("Dispatch 6: Kapatagan can be reached again");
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
