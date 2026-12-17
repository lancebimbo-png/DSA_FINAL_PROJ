import java.util.Scanner;

// Main.java: interactive console menu with a text map of the town.
// It only reads input and prints; every action is a call to Dispatcher.
public class Main {

    private static final Scanner in = new Scanner(System.in);
    private static final Graph graph = Town.buildGraph();
    private static final Dispatcher dispatcher = new Dispatcher(graph);
    private static int nextId = Town.FIRST_INCIDENT_ID; // id for the next reported incident

    public static void main(String[] args) {
        Town.addUnits(dispatcher);
        System.out.println("=== EMERGENCY DISPATCH ===");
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
        for (int i = 0; i < Town.PLACE.length; i++) {
            System.out.println((i + 1) + ") " + Town.PLACE[i]);
        }
        int place = readInt("Where? ", 1, Town.PLACE.length) - 1;
        int severity = readInt("Severity (1 minor - 5 critical): ", 1, 5);
        dispatcher.reportIncident(nextId, severity, place);
        System.out.println("Reported incident #" + nextId + " at " + Town.PLACE[place]);
        nextId++;
    }

    private static void changeRoad() {
        for (int i = 0; i < Town.ROADS.length; i++) {
            int[] r = Town.ROADS[i];
            int minutes = graph.getWeight(r[0], r[1]); // -1 means the road is closed
            System.out.println((i + 1) + ") " + Town.PLACE[r[0]] + " - " + Town.PLACE[r[1]]
                    + (minutes == -1 ? "  CLOSED" : "  " + minutes + " min"));
        }
        int[] road = Town.ROADS[readInt("Which road? ", 1, Town.ROADS.length) - 1];
        int minutes = readInt("Minutes (0-999), or -1 to close it: ", -1, 999);
        System.out.println(Town.setRoad(dispatcher, graph, road[0], road[1], minutes));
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

    // ---------- status and map ----------

    private static void printStatus() {
        System.out.println();
        printMap();
        System.out.println("U1 = free unit   u1 = busy unit   !101 = incident   XX = closed road");

        System.out.println("\nUnits");
        for (int id = 1; id <= Town.UNIT_COUNT; id++) {
            Unit u = dispatcher.getUnit(id);
            System.out.println("  U" + id + "  " + u.type + ", "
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
    }

    private static final int CELL_WIDTH = 30;
    private static final int CELL_HEIGHT = 4;
    private static final int LINE_OFFSET = 4; // vertical roads start under the 5th letter

    // Draws on a grid of characters: roads first, then place names and markers on top.
    private static void printMap() {
        char[][] grid = new char[3 * CELL_HEIGHT + 2][3 * CELL_WIDTH];
        for (char[] row : grid) {
            for (int i = 0; i < row.length; i++) {
                row[i] = ' ';
            }
        }
        for (int[] r : Town.ROADS) {
            drawRoad(grid, r[0], r[1]);
        }
        for (int p = 0; p < Town.PLACE.length; p++) {
            int x = Town.COL[p] * CELL_WIDTH;
            int y = Town.ROW[p] * CELL_HEIGHT;
            write(grid, y, x, "[" + Town.PLACE[p] + "]");
            String markers = Town.markers(dispatcher, p, nextId);
            int room = CELL_WIDTH - LINE_OFFSET - 4;
            if (markers.length() > room) {
                markers = markers.substring(0, room - 2) + ".."; // full list is printed below the map
            }
            write(grid, y + 1, x + LINE_OFFSET + 2, markers);
        }
        for (char[] row : grid) {
            System.out.println(new String(row).stripTrailing());
        }
    }

    private static void drawRoad(char[][] grid, int a, int b) {
        // Make a the upper (or left) end, so we always draw downward and to the right.
        if (Town.ROW[a] > Town.ROW[b] || (Town.ROW[a] == Town.ROW[b] && Town.COL[a] > Town.COL[b])) {
            int t = a;
            a = b;
            b = t;
        }
        int x1 = Town.COL[a] * CELL_WIDTH + LINE_OFFSET;
        int y1 = Town.ROW[a] * CELL_HEIGHT;
        int x2 = Town.COL[b] * CELL_WIDTH;
        int y2 = Town.ROW[b] * CELL_HEIGHT;
        int minutes = graph.getWeight(a, b);
        String label = minutes == -1 ? "XX" : String.valueOf(minutes);

        for (int y = y1 + 1; y < y2; y++) { // down (skipped when both are in the same row)
            grid[y][x1] = '|';
        }
        if (Town.COL[a] == Town.COL[b]) {
            write(grid, y2 - 2, x1 + 2, label);
            return;
        }
        for (int x = x1; x < x2; x++) { // across
            grid[y2][x] = '-';
        }
        if (y1 != y2) {
            grid[y2][x1] = '+'; // the corner of the one road that bends
        }
        write(grid, y2, x2 - 6, " " + label + " ");
    }

    private static void write(char[][] grid, int y, int x, String text) {
        for (int i = 0; i < text.length(); i++) {
            grid[y][x + i] = text.charAt(i);
        }
    }
}
