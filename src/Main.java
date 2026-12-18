import java.util.Scanner;

// Main.java: interactive console menu for the Digos City map.
// It only reads input and prints; every action is a call to Dispatcher.
public class Main {

    private static final Scanner in = new Scanner(System.in);
    private static final Graph graph = Town.buildGraph();
    private static final Dispatcher dispatcher = new Dispatcher(graph);
    private static int nextId = Town.FIRST_INCIDENT_ID; // id for the next reported incident

    public static void main(String[] args) {
        Town.addUnits(dispatcher);
        System.out.println("=== DIGOS CITY EMERGENCY DISPATCH ===");
        while (true) {
            printStatus();
            printMenu();
            int choice = readInt("Choose: ", 0, 8);
            if (choice == 0) {
                System.out.println("Goodbye.");
                return;
            }
            System.out.println();
            try {
                doAction(choice);
            } catch (IllegalArgumentException | IllegalStateException e) {
                // The Dispatcher refused, e.g. completing an incident that is not assigned.
                System.out.println("Not possible: " + e.getMessage());
            }
            pause();
        }
    }

    private static void printMenu() {
        System.out.println();
        System.out.println("1) Report incident      5) Cancel incident");
        System.out.println("2) Dispatch next        6) Change, close or reopen a road");
        System.out.println("3) Complete incident    7) Retry unreachable incident");
        System.out.println("4) Change severity      8) Run the scripted demo");
        System.out.println("0) Exit");
    }

    private static void doAction(int choice) {
        switch (choice) {
            case 1:
                reportIncident();
                break;
            case 2:
                Demo.show(dispatcher.dispatchNext());
                break;
            case 3: {
                int id = readIncidentId();
                Unit u = dispatcher.completeIncident(id);
                System.out.println("Incident #" + id + " completed. " + u.type + " #" + u.id
                        + " is free at " + Town.PLACE[u.location]);
                break;
            }
            case 4: {
                int id = readIncidentId();
                int severity = readInt("New severity (1 minor - 5 critical): ", 1, 5);
                dispatcher.changeSeverity(id, severity);
                System.out.println("Incident #" + id + " now has severity " + severity);
                break;
            }
            case 5: {
                int id = readIncidentId();
                dispatcher.cancelIncident(id);
                System.out.println("Incident #" + id + " cancelled");
                break;
            }
            case 6:
                changeRoad();
                break;
            case 7: {
                int id = readIncidentId();
                dispatcher.retryIncident(id);
                System.out.println("Incident #" + id + " is back in the queue");
                break;
            }
            case 8:
                Demo.main(new String[0]); // uses its own town, so this one is not changed
                break;
        }
    }

    private static void reportIncident() {
        printPlaces();
        int place = readInt("Which barangay? ", 1, Town.PLACE.length) - 1;
        int severity = readInt("Severity (1 minor - 5 critical): ", 1, 5);
        dispatcher.reportIncident(nextId, severity, place);
        System.out.println("Reported incident #" + nextId + " at " + Town.PLACE[place]);
        nextId++;
    }

    // Two steps: pick a barangay, then one of the roads that leave it.
    private static void changeRoad() {
        printPlaces();
        int from = readInt("Road from which barangay? ", 1, Town.PLACE.length) - 1;
        int[] roadIndex = new int[Town.ROADS.length]; // menu number -> index in Town.ROADS
        int count = 0;
        for (int i = 0; i < Town.ROADS.length; i++) {
            int[] r = Town.ROADS[i];
            if (r[0] == from || r[1] == from) {
                int to = r[0] == from ? r[1] : r[0];
                int minutes = graph.getWeight(from, to); // -1 means the road is closed
                roadIndex[count] = i;
                count++;
                System.out.println(count + ") to " + Town.PLACE[to]
                        + (minutes == -1 ? "  CLOSED" : "  " + minutes + " min"));
            }
        }
        int[] road = Town.ROADS[roadIndex[readInt("Which road? ", 1, count) - 1]];
        int minutes = readInt("Minutes (0-999), or -1 to close it: ", -1, 999);
        System.out.println(Town.setRoad(dispatcher, graph, road[0], road[1], minutes));
    }

    // All 26 barangays in two columns, numbered from 1.
    private static void printPlaces() {
        int half = (Town.PLACE.length + 1) / 2;
        for (int i = 0; i < half; i++) {
            String left = String.format("%2d) %-22s", i + 1, Town.PLACE[i]);
            String right = i + half < Town.PLACE.length
                    ? String.format("%2d) %s", i + half + 1, Town.PLACE[i + half]) : "";
            System.out.println(left + right);
        }
    }

    // ---------- input ----------

    // Keeps asking until the user types a whole number from min to max.
    private static int readInt(String prompt, int min, int max) {
        while (true) {
            System.out.print(prompt);
            String line = readLine().trim();
            try {
                int value = Integer.parseInt(line);
                if (value >= min && value <= max) {
                    return value;
                }
            } catch (NumberFormatException e) {
                // Not a number: fall through to the message below and ask again.
            }
            System.out.println("Please type a number from " + min + " to " + max + ".");
        }
    }

    private static int readIncidentId() {
        if (nextId == Town.FIRST_INCIDENT_ID) {
            throw new IllegalStateException("no incidents have been reported yet");
        }
        return readInt("Incident number: ", Town.FIRST_INCIDENT_ID, nextId - 1);
    }

    private static void pause() {
        System.out.print("\nPress Enter to continue...");
        readLine();
    }

    private static String readLine() {
        if (!in.hasNextLine()) { // input was closed (Ctrl+Z), so there is nothing left to read
            System.out.println("\nGoodbye.");
            System.exit(0);
        }
        return in.nextLine();
    }

    // ---------- status ----------

    private static void printStatus() {
        System.out.println();
        System.out.println("Units");
        for (int id = 1; id <= Town.UNIT_COUNT; id++) {
            Unit u = dispatcher.getUnit(id);
            System.out.println("  " + u.type + " " + id + ": "
                    + (u.busy ? "busy (sent from " : "free (at ") + Town.PLACE[u.location] + ")");
        }

        System.out.println("Incidents");
        boolean any = false;
        for (int id = Town.FIRST_INCIDENT_ID; id < nextId; id++) {
            Incident inc = dispatcher.getIncident(id);
            if (inc != null) { // null = completed or cancelled
                any = true;
                System.out.println("  " + Town.incidentText(inc)
                        + (inc == dispatcher.peekNext() ? "  <- next" : ""));
            }
        }
        if (!any) {
            System.out.println("  none");
        }

        // Only the barangays that have something in them.
        System.out.println("Where things are   (U1 = free unit, u1 = busy unit, !101 = incident)");
        for (int p = 0; p < Town.PLACE.length; p++) {
            String markers = Town.markers(dispatcher, p, nextId);
            if (!markers.isEmpty()) {
                System.out.println("  " + Town.PLACE[p] + ": " + markers);
            }
        }
    }
}
