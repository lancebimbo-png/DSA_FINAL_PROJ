// Town.java: the map of Digos City shared by the demo, the console menu and the window.
// The roads follow a description of which barangays border each other. It was not
// checked against an official map, and the travel minutes are made up.
// It only holds data and small text helpers; all the logic is in Dispatcher.
public class Town {

    // The 26 barangays of Digos City. The comment after each road line below names its
    // first place; index numbers are the positions in this array.
    static final String[] PLACE = {
            "Aplaya", "Balabag", "Binaton", "Cogon", "Colorado",
            "Dawis", "Dulangan", "Goma", "Igpit", "Kapatagan",
            "Kiagot", "Lungag", "Mahayahay", "Matti", "Ruparan",
            "San Agustin", "San Jose", "San Miguel (Odaca)", "San Roque", "Sinawilan",
            "Soong", "Tiguman", "Tres de Mayo", "Zone 1 (Poblacion)", "Zone 2 (Poblacion)",
            "Zone 3 (Poblacion)"
    };

    // Where each place is drawn: X from 0 (west) to 100 (east, the coast), Y from
    // 0 (north, the Mt. Apo side) to 100 (south). Placed by hand, roughly.
    static final int[] X = { 92, 20, 28, 76, 88, 92, 46, 16, 52, 38, 60, 10,  4, 59, 42, 47, 76, 74, 30, 46, 26, 98, 60, 72, 76, 74 };
    static final int[] Y = { 58, 30, 39, 38, 22, 80, 16, 14, 94,  2, 46, 46, 30, 79, 36, 55, 99, 86, 75, 72, 54, 34, 62, 52, 63, 74 };

    // Every road as { place, place, minutes }: one road for each pair of barangays that
    // border each other. The minutes are made up from the distance on the map.
    static final int[][] ROADS = {
            { 0, 3, 12 }, { 0, 5, 10 }, { 0, 21, 11 }, { 0, 23, 9 }, { 0, 24, 8 }, { 0, 25, 11 }, // Aplaya
            { 1, 2, 5 }, { 1, 7, 7 }, { 1, 11, 9 }, { 1, 12, 7 }, // Balabag
            { 2, 6, 13 }, { 2, 11, 9 }, { 2, 14, 7 }, { 2, 20, 7 }, // Binaton
            { 3, 4, 9 }, { 3, 10, 8 }, { 3, 23, 7 }, // Cogon
            { 4, 21, 7 }, // Colorado
            { 5, 16, 11 }, { 5, 17, 9 }, // Dawis
            { 6, 7, 14 }, { 6, 9, 7 }, { 6, 14, 9 }, { 6, 15, 15 }, // Dulangan
            { 7, 9, 11 }, { 7, 12, 9 }, // Goma
            { 8, 13, 8 }, { 8, 16, 11 }, { 8, 17, 11 }, { 8, 19, 10 }, // Igpit
            { 10, 14, 9 }, { 10, 15, 7 }, { 10, 19, 13 }, { 10, 22, 7 }, { 10, 23, 6 }, // Kiagot
            { 11, 12, 8 }, { 11, 20, 8 }, // Lungag
            { 13, 17, 8 }, { 13, 18, 13 }, { 13, 19, 7 }, { 13, 22, 8 }, { 13, 25, 7 }, // Matti
            { 14, 15, 9 }, { 14, 20, 11 }, // Ruparan
            { 15, 18, 12 }, { 15, 19, 8 }, { 15, 20, 10 }, // San Agustin
            { 16, 17, 6 }, // San Jose
            { 17, 25, 5 }, // San Miguel
            { 18, 19, 7 }, { 18, 20, 10 }, // San Roque
            { 19, 22, 8 }, // Sinawilan
            { 22, 23, 7 }, { 22, 24, 7 }, { 22, 25, 8 }, // Tres de Mayo
            { 23, 24, 5 }, // Zone 1
            { 24, 25, 5 }  // Zone 2
    };

    static final String[] TYPES = { "Fire", "Medical", "Crime", "Accident" };

    static final int UNIT_COUNT = 5; // unit ids are 1 to 5
    static final int FIRST_INCIDENT_ID = 101; // incident ids count up from here

    static Graph buildGraph() {
        Graph g = new Graph(PLACE.length);
        for (int[] r : ROADS) {
            g.addEdge(r[0], r[1], r[2]);
        }
        return g;
    }

    static void addUnits(Dispatcher d) {
        d.addUnit(1, "Ambulance", place("Zone 1 (Poblacion)"));
        d.addUnit(2, "Fire truck", place("Tres de Mayo"));
        d.addUnit(3, "Ambulance", place("Dulangan"));
        d.addUnit(4, "Police car", place("Aplaya"));
        d.addUnit(5, "Fire truck", place("Soong"));
    }

    // Index of a barangay by its name, e.g. place("Matti") = 13. Linear search is fine
    // for 26 names, and it keeps the demo readable.
    static int place(String name) {
        for (int i = 0; i < PLACE.length; i++) {
            if (PLACE[i].equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException("No such barangay: " + name);
    }

    // "Dulangan -> Ruparan -> Kiagot"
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
