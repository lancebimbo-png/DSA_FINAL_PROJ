// Town.java: the example town shared by the demo, the console menu and the window.
// It only holds data and small text helpers; all the logic is in Dispatcher.
public class Town {

    static final String[] PLACE = {
            "Town Hall", "Public Market", "District Hospital", "Central School", "Bus Terminal",
            "Fire Station", "Riverside", "Hillcrest", "Port Area", "Farview"
    };

    // Where each place is drawn on the map: COL is left to right, ROW is top to bottom.
    static final int[] COL = { 1, 2, 0, 1, 2, 0, 1, 1, 2, 2 };
    static final int[] ROW = { 3, 3, 2, 2, 2, 0, 1, 0, 1, 0 };

    // Every road as { place, place, minutes }.
    static final int[][] ROADS = {
            { 0, 1, 3 }, { 0, 2, 4 }, { 0, 3, 2 }, { 1, 4, 5 }, { 2, 3, 5 },
            { 2, 5, 6 }, { 3, 4, 3 }, { 3, 6, 6 }, { 4, 8, 4 }, { 5, 7, 5 },
            { 6, 7, 2 }, { 6, 8, 7 }, { 7, 9, 8 } // 7-9 is the only road to Farview
    };

    static final int UNIT_COUNT = 3; // unit ids are 1, 2, 3
    static final int FIRST_INCIDENT_ID = 101; // incident ids count up from here

    static Graph buildGraph() {
        Graph g = new Graph(PLACE.length);
        for (int[] r : ROADS) {
            g.addEdge(r[0], r[1], r[2]);
        }
        return g;
    }

    static void addUnits(Dispatcher d) {
        d.addUnit(1, "Ambulance", 2);
        d.addUnit(2, "Fire truck", 5);
        d.addUnit(3, "Ambulance", 4);
    }

    // "Fire Station -> Hillcrest -> Riverside"
    static String routeText(int[] path) {
        StringBuilder route = new StringBuilder();
        for (int i = 0; i < path.length; i++) {
            if (i > 0) {
                route.append(" -> ");
            }
            route.append(PLACE[path[i]]);
        }
        return route.toString();
    }

    // One line about an incident, for the lists in both views.
    static String incidentText(Incident inc) {
        String text = "#" + inc.id + "  severity " + inc.severity + "  " + PLACE[inc.location]
                + "  " + inc.status;
        if (inc.status == Incident.Status.ASSIGNED) {
            text += " to U" + inc.assignedUnit.id;
        }
        return text;
    }

    // What is at a place right now: "U2" = free unit, "u2" = busy unit (shown where it
    // started from), "!102" = incident. Incident ids run from 101 up to nextId - 1.
    static String markers(Dispatcher d, int place, int nextId) {
        StringBuilder text = new StringBuilder();
        for (int id = 1; id <= UNIT_COUNT; id++) {
            Unit u = d.getUnit(id);
            if (u.location == place) {
                text.append(u.busy ? "u" : "U").append(id).append(' ');
            }
        }
        for (int id = FIRST_INCIDENT_ID; id < nextId; id++) {
            Incident inc = d.getIncident(id);
            if (inc != null && inc.location == place) { // null = completed or cancelled
                text.append('!').append(id).append(' ');
            }
        }
        return text.toString().trim();
    }

    // Closes a road (minutes = -1), changes its time, or reopens it if it was closed.
    // Returns a message saying what happened.
    static String setRoad(Dispatcher d, Graph g, int u, int v, int minutes) {
        String name = PLACE[u] + " - " + PLACE[v];
        if (minutes == -1) {
            return d.closeRoad(u, v) ? "Closed " + name : name + " is already closed";
        }
        if (g.hasEdge(u, v)) {
            d.updateRoad(u, v, minutes);
            return name + " now takes " + minutes + " min";
        }
        d.openRoad(u, v, minutes);
        return "Reopened " + name + " (" + minutes + " min)";
    }
}
