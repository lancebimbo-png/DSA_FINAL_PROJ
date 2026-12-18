import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

// WindowApp.java: a live window for Digos City. A game clock runs (1 game minute =
// 1 real second), sent units drive along their route on the map, and an activity log
// lists everything that happens. All dispatch decisions are calls to Dispatcher.
public class WindowApp extends JFrame {

    private static final int START_OF_DAY = 8 * 60; // the clock starts at 08:00

    private final Graph graph = Town.buildGraph();
    private final Dispatcher dispatcher = new Dispatcher(graph);
    private int nextId = Town.FIRST_INCIDENT_ID;
    private String[] typeOf = new String[16]; // typeOf[id - FIRST_INCIDENT_ID] = "Fire", ...

    // The game clock, and the trip of every busy unit (index = unit id, null = free).
    private double now = 0; // game minutes since 08:00
    private final Timer timer = new Timer(100, e -> tick(0.1)); // every 0.1 s = 0.1 game min
    private final Trip[] trip = new Trip[Town.UNIT_COUNT + 1];
    private final int[] tripIncident = new int[Town.UNIT_COUNT + 1]; // incident each unit is going to
    private final boolean[] arrivalLogged = new boolean[Town.UNIT_COUNT + 1];

    private final JComboBox<String> placeBox = new JComboBox<>(Town.PLACE);
    private final JComboBox<String> typeBox = new JComboBox<>(Town.TYPES);
    private final JComboBox<Integer> severityBox = new JComboBox<>(new Integer[] { 1, 2, 3, 4, 5 });
    private final JComboBox<String> roadBox = new JComboBox<>();
    private final JSpinner minutesBox = new JSpinner(new SpinnerNumberModel(10, 0, 999, 1));
    private final DefaultListModel<Row> rows = new DefaultListModel<>();
    private final JList<Row> incidentList = new JList<>(rows);
    private final JTextArea unitsText = new JTextArea(Town.UNIT_COUNT, 30);
    private final JTextArea log = new JTextArea(6, 40);
    private final JLabel clock = new JLabel();
    private final JButton pauseButton = new JButton("Pause");
    private final MapPanel map = new MapPanel(); // must come after placeBox, which it uses

    // One line of the incident list. It remembers the id so buttons know what is selected.
    private static class Row {
        final int id;
        final String text;

        Row(int id, String text) {
            this.id = id;
            this.text = text;
        }

        @Override
        public String toString() { // JList shows this text
            return text;
        }
    }

    // A button's work: does something and returns the message for the activity log.
    private interface Action {
        String run();
    }

    public static void main(String[] args) {
        // Swing windows must be created on Swing's own thread.
        SwingUtilities.invokeLater(() -> {
            WindowApp app = new WindowApp();
            app.setVisible(true);
            app.timer.start();
        });
    }

    WindowApp() {
        super("Digos City Emergency Dispatch");
        Town.addUnits(dispatcher);
        for (int[] r : Town.ROADS) {
            roadBox.addItem(Town.PLACE[r[0]] + " - " + Town.PLACE[r[1]]);
        }

        // Top bar: the clock and the pause button.
        clock.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        pauseButton.addActionListener(e -> {
            if (timer.isRunning()) {
                timer.stop();
                pauseButton.setText("Resume");
            } else {
                timer.start();
                pauseButton.setText("Pause");
            }
        });
        JPanel top = new JPanel(new BorderLayout(10, 0));
        top.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        top.add(clock, BorderLayout.WEST);
        top.add(new JLabel("1 game minute = 1 second.  Click a barangay, then press Report."),
                BorderLayout.CENTER);
        top.add(pauseButton, BorderLayout.EAST);

        // Center: the map, with the activity log under it.
        log.setEditable(false);
        log.setLineWrap(true); // long lines continue on the next line
        log.setWrapStyleWord(true); // and break between words
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JScrollPane logScroll = new JScrollPane(log);
        logScroll.setBorder(BorderFactory.createTitledBorder("Activity log"));
        JPanel center = new JPanel(new BorderLayout());
        center.add(map, BorderLayout.CENTER);
        center.add(logScroll, BorderLayout.SOUTH);

        // Right side: units, incidents, buttons.
        unitsText.setEditable(false);
        unitsText.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        unitsText.setBorder(BorderFactory.createTitledBorder("Units"));
        JScrollPane listScroll = new JScrollPane(incidentList);
        listScroll.setBorder(BorderFactory.createTitledBorder("Incidents (select one for the buttons below)"));
        JPanel side = new JPanel(new BorderLayout(0, 6));
        side.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 8));
        side.setPreferredSize(new Dimension(410, 0));
        side.add(unitsText, BorderLayout.NORTH);
        side.add(listScroll, BorderLayout.CENTER);
        side.add(buildControls(), BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);
        add(side, BorderLayout.EAST);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        for (int id = 1; id <= Town.UNIT_COUNT; id++) {
            addToLog(unitName(id) + " is ready at " + Town.PLACE[dispatcher.getUnit(id).location]);
        }
        refresh();
        pack();
        setLocationRelativeTo(null); // center on the screen
    }

    // ---------- the clock ----------

    // Moves the game clock forward. The timer calls this; a test can call it too.
    void tick(double minutes) {
        now += minutes;
        for (int id = 1; id <= Town.UNIT_COUNT; id++) {
            if (trip[id] != null && trip[id].arrived(now) && !arrivalLogged[id]) {
                arrivalLogged[id] = true;
                addToLog(unitName(id) + " arrived at " + incidentName(tripIncident[id])
                        + ". Press Complete when done.");
                refresh(); // the incident's line changes to ON SCENE
            }
        }
        updateUnits();
        map.repaint();
    }

    private String clockText() {
        int minutes = START_OF_DAY + (int) now;
        return String.format("%02d:%02d", (minutes / 60) % 24, minutes % 60);
    }

    // ---------- buttons ----------

    private JPanel buildControls() {
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 5)); // two columns, as many rows as needed
        p.add(new JLabel("Barangay"));
        p.add(placeBox);
        p.add(new JLabel("Type"));
        p.add(typeBox);
        p.add(new JLabel("Severity (5 = critical)"));
        p.add(severityBox);
        p.add(button("Report", this::report));
        p.add(button("Dispatch next", this::dispatch));

        p.add(button("Change severity", () -> {
            int id = selectedId();
            dispatcher.changeSeverity(id, severity());
            return incidentName(id) + " is now severity " + severity();
        }));
        p.add(button("Complete", this::complete));
        p.add(button("Cancel", this::cancel));
        p.add(button("Retry (if no route)", () -> {
            int id = selectedId();
            dispatcher.retryIncident(id);
            return incidentName(id) + " is back in the queue";
        }));

        p.add(new JLabel("Road"));
        p.add(roadBox);
        p.add(new JLabel("Minutes"));
        p.add(minutesBox);
        p.add(button("Set time / reopen", () -> setRoad((Integer) minutesBox.getValue())));
        p.add(button("Close road", () -> setRoad(-1)));
        return p;
    }

    // Makes a button that runs the action, logs its message and redraws everything.
    private JButton button(String text, Action action) {
        JButton b = new JButton(text);
        b.addActionListener(e -> {
            try {
                addToLog(action.run());
            } catch (IllegalArgumentException | IllegalStateException ex) {
                addToLog("Not possible: " + ex.getMessage());
            }
            refresh();
        });
        return b;
    }

    private String report() {
        int id = nextId++;
        if (id - Town.FIRST_INCIDENT_ID == typeOf.length) { // full: make the array twice as big
            String[] bigger = new String[typeOf.length * 2];
            for (int i = 0; i < typeOf.length; i++) {
                bigger[i] = typeOf[i];
            }
            typeOf = bigger;
        }
        typeOf[id - Town.FIRST_INCIDENT_ID] = (String) typeBox.getSelectedItem();
        dispatcher.reportIncident(id, severity(), placeBox.getSelectedIndex());
        return "Reported " + incidentName(id) + ", severity " + severity();
    }

    private String dispatch() {
        Dispatcher.DispatchResult r = dispatcher.dispatchNext();
        switch (r.kind) {
            case ASSIGNED: {
                int unit = r.unit.id;
                trip[unit] = new Trip(r.path, graph, now); // the unit starts driving now
                tripIncident[unit] = r.incident.id;
                arrivalLogged[unit] = false;
                return "Sent " + unitName(unit) + " to " + incidentName(r.incident.id) + ": "
                        + Town.routeText(r.path) + " (" + r.travelTime + " min)";
            }
            case NO_ROUTE:
                return "NO ROUTE to " + incidentName(r.incident.id)
                        + " from any free unit. Reopen a road, then press Retry.";
            case NO_FREE_UNITS:
                return incidentName(r.incident.id) + " is waiting: no free units";
            default:
                return "No incidents are waiting";
        }
    }

    private String complete() {
        int id = selectedId();
        Incident inc = dispatcher.getIncident(id);
        if (inc.status == Incident.Status.ASSIGNED && !trip[inc.assignedUnit.id].arrived(now)) {
            throw new IllegalStateException(unitName(inc.assignedUnit.id) + " has not arrived yet");
        }
        String name = incidentName(id); // before completing removes it
        Unit u = dispatcher.completeIncident(id); // throws if the incident is not assigned
        trip[u.id] = null;
        return name + " done. " + unitName(u.id) + " is free at " + Town.PLACE[u.location];
    }

    private String cancel() {
        int id = selectedId();
        String name = incidentName(id); // before it is removed
        Incident inc = dispatcher.getIncident(id);
        Unit u = inc.status == Incident.Status.ASSIGNED ? inc.assignedUnit : null;
        dispatcher.cancelIncident(id);
        if (u == null) {
            return name + " cancelled";
        }
        trip[u.id] = null; // Dispatcher frees the unit where it started
        return name + " cancelled. " + unitName(u.id) + " returns to " + Town.PLACE[u.location];
    }

    private String setRoad(int minutes) {
        int[] r = Town.ROADS[roadBox.getSelectedIndex()];
        return Town.setRoad(dispatcher, graph, r[0], r[1], minutes);
    }

    private int severity() {
        return (Integer) severityBox.getSelectedItem();
    }

    private int selectedId() {
        Row row = incidentList.getSelectedValue();
        if (row == null) {
            throw new IllegalStateException("select an incident in the list first");
        }
        return row.id;
    }

    // ---------- text ----------

    // "Fire #101 at Matti". Only for incidents still in the dispatcher.
    private String incidentName(int id) {
        Incident inc = dispatcher.getIncident(id);
        return typeOf[id - Town.FIRST_INCIDENT_ID] + " #" + id + " at " + Town.PLACE[inc.location];
    }

    private String unitName(int id) {
        return dispatcher.getUnit(id).type + " " + id;
    }

    private void addToLog(String message) {
        log.append(clockText() + "  " + message + "\n");
        log.setCaretPosition(log.getDocument().getLength()); // scroll to the newest line
    }

    // One line per unit: free, en route with ETA, or on scene.
    private void updateUnits() {
        clock.setText(clockText());
        StringBuilder text = new StringBuilder();
        for (int id = 1; id <= Town.UNIT_COUNT; id++) {
            text.append(id > 1 ? "\n" : "").append(unitName(id)).append(": ");
            if (trip[id] == null) {
                text.append("free at ").append(Town.PLACE[dispatcher.getUnit(id).location]);
            } else if (!trip[id].arrived(now)) {
                text.append("EN ROUTE to #").append(tripIncident[id])
                        .append(", ETA ").append(trip[id].minutesLeft(now)).append(" min");
            } else {
                text.append("ON SCENE at ").append(incidentName(tripIncident[id]));
            }
        }
        unitsText.setText(text.toString());
    }

    // Rebuilds the incident list (keeping the selection), the units and the map.
    private void refresh() {
        Row selected = incidentList.getSelectedValue();
        rows.clear();
        for (int id = Town.FIRST_INCIDENT_ID; id < nextId; id++) {
            Incident inc = dispatcher.getIncident(id);
            if (inc == null) { // completed or cancelled
                continue;
            }
            String state;
            if (inc.status == Incident.Status.QUEUED) {
                state = inc == dispatcher.peekNext() ? "WAITING (next)" : "WAITING";
            } else if (inc.status == Incident.Status.UNREACHABLE) {
                state = "NO ROUTE";
            } else {
                int unit = inc.assignedUnit.id;
                state = (trip[unit].arrived(now) ? "ON SCENE: " : "EN ROUTE: ") + unitName(unit);
            }
            rows.addElement(new Row(id, "#" + id + " " + typeOf[id - Town.FIRST_INCIDENT_ID]
                    + ", sev " + inc.severity + ", " + Town.PLACE[inc.location] + ", " + state));
            if (selected != null && selected.id == id) {
                incidentList.setSelectedIndex(rows.size() - 1);
            }
        }
        updateUnits();
        map.repaint();
    }

    // ---------- map ----------

    private class MapPanel extends JPanel {
        private static final int RADIUS = 7; // size of a place's circle
        private final Font nameFont = new Font(Font.SANS_SERIF, Font.BOLD, 12);
        private final Font smallFont = new Font(Font.SANS_SERIF, Font.PLAIN, 10);
        private final Color green = new Color(0, 150, 70);

        MapPanel() {
            setPreferredSize(new Dimension(800, 520));
            setBackground(Color.WHITE);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    // A click on a circle or on its name selects that barangay.
                    for (int p = 0; p < Town.PLACE.length; p++) {
                        int nameWidth = getFontMetrics(nameFont).stringWidth(Town.PLACE[p]);
                        boolean onCircle = Math.abs(e.getX() - x(p)) <= RADIUS + 3
                                && Math.abs(e.getY() - y(p)) <= RADIUS + 3;
                        boolean onName = e.getX() >= x(p) + RADIUS && e.getX() <= x(p) + RADIUS + 4 + nameWidth
                                && Math.abs(e.getY() - y(p)) <= 8;
                        if (onCircle || onName) {
                            placeBox.setSelectedIndex(p);
                            repaint();
                            return;
                        }
                    }
                }
            });
            placeBox.addActionListener(e -> repaint()); // the selected place is drawn bigger
        }

        // Pixel position of a place. Town.X and Town.Y go from 0 to 100, so they are
        // stretched to the panel, leaving room on the right for the names.
        private int x(int place) {
            return 25 + Town.X[place] * (getWidth() - 140) / 100;
        }

        private int y(int place) {
            return 20 + Town.Y[place] * (getHeight() - 70) / 100;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            for (int[] r : Town.ROADS) {
                drawRoad(g, r[0], r[1]);
            }
            for (int p = 0; p < Town.PLACE.length; p++) {
                drawPlace(g, p);
            }
            for (int id = 1; id <= Town.UNIT_COUNT; id++) {
                if (trip[id] != null && !trip[id].arrived(now)) {
                    drawMovingUnit(g, id);
                }
            }
            g.setFont(nameFont);
            g.setColor(Color.DARK_GRAY);
            g.drawString("Blue = free unit   Numbered dot = unit driving   Orange = on scene   "
                    + "Red = incident   Dashed = closed", 12, getHeight() - 10);
        }

        private void drawRoad(Graphics2D g, int a, int b) {
            int minutes = graph.getWeight(a, b); // -1 means the road is closed
            if (minutes == -1) {
                g.setColor(new Color(200, 60, 60));
                g.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0,
                        new float[] { 5, 5 }, 0)); // 5 pixels on, 5 pixels off
            } else if (onActiveRoute(a, b)) {
                g.setColor(green);
                g.setStroke(new BasicStroke(5));
            } else {
                g.setColor(new Color(170, 170, 170));
                g.setStroke(new BasicStroke(2));
            }
            g.drawLine(x(a), y(a), x(b), y(b));

            String label = minutes == -1 ? "X" : String.valueOf(minutes);
            g.setFont(smallFont);
            int midX = (x(a) + x(b)) / 2;
            int midY = (y(a) + y(b)) / 2;
            int width = g.getFontMetrics().stringWidth(label);
            g.setColor(Color.WHITE); // white box so the line does not cross the number
            g.fillRect(midX - width / 2 - 2, midY - 6, width + 4, 12);
            g.setColor(minutes == -1 ? new Color(200, 60, 60) : Color.GRAY);
            g.drawString(label, midX - width / 2, midY + 4);
        }

        // True if road a-b is part of the route of a unit that is still driving.
        private boolean onActiveRoute(int a, int b) {
            for (int id = 1; id <= Town.UNIT_COUNT; id++) {
                if (trip[id] == null || trip[id].arrived(now)) {
                    continue;
                }
                int[] route = trip[id].route;
                for (int i = 0; i + 1 < route.length; i++) {
                    if ((route[i] == a && route[i + 1] == b) || (route[i] == b && route[i + 1] == a)) {
                        return true;
                    }
                }
            }
            return false;
        }

        // A numbered dot part of the way along the road the unit is on.
        private void drawMovingUnit(Graphics2D g, int id) {
            Trip t = trip[id];
            double pos = t.position(now);
            int road = (int) pos; // which road; the unit is driving, so road < route.length - 1
            double along = pos - road; // how far along it, 0.0 to 1.0
            int from = t.route[road];
            int to = t.route[road + 1];
            int px = (int) (x(from) + (x(to) - x(from)) * along);
            int py = (int) (y(from) + (y(to) - y(from)) * along);
            g.setColor(new Color(30, 90, 200));
            g.fillOval(px - 11, py - 11, 22, 22);
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(2));
            g.drawOval(px - 11, py - 11, 22, 22);
            g.setFont(nameFont);
            g.drawString(String.valueOf(id), px - 3, py + 5);
        }

        // A circle with the name to its right, and colored tags under the name.
        private void drawPlace(Graphics2D g, int p) {
            boolean selected = p == placeBox.getSelectedIndex();
            int r = selected ? RADIUS + 3 : RADIUS;
            g.setColor(selected ? new Color(255, 200, 60) : new Color(255, 244, 214));
            g.fillOval(x(p) - r, y(p) - r, 2 * r, 2 * r);
            g.setColor(Color.BLACK);
            g.setStroke(new BasicStroke(selected ? 2 : 1));
            g.drawOval(x(p) - r, y(p) - r, 2 * r, 2 * r);
            g.setFont(nameFont);
            g.drawString(Town.PLACE[p], x(p) + RADIUS + 4, y(p) + 5);

            // Tags: free units here, units on scene here, incidents here.
            int tagX = x(p) + RADIUS + 4;
            int tagY = y(p) + 8;
            for (int id = 1; id <= Town.UNIT_COUNT; id++) {
                Unit u = dispatcher.getUnit(id);
                if (trip[id] == null && u.location == p) {
                    tagX = drawTag(g, "U" + id, new Color(30, 90, 200), tagX, tagY);
                } else if (trip[id] != null && trip[id].arrived(now)
                        && dispatcher.getIncident(tripIncident[id]).location == p) {
                    tagX = drawTag(g, "U" + id + " on scene", new Color(230, 120, 0), tagX, tagY);
                }
            }
            for (int id = Town.FIRST_INCIDENT_ID; id < nextId; id++) {
                Incident inc = dispatcher.getIncident(id);
                if (inc != null && inc.location == p) { // null = completed or cancelled
                    tagX = drawTag(g, "!" + id, new Color(200, 30, 30), tagX, tagY);
                }
            }
        }

        // Draws one small colored tag and returns where the next tag starts.
        private int drawTag(Graphics2D g, String text, Color color, int tagX, int tagY) {
            g.setFont(smallFont);
            int tagWidth = g.getFontMetrics().stringWidth(text) + 6;
            g.setColor(color);
            g.fillRect(tagX, tagY, tagWidth, 13);
            g.setColor(Color.WHITE);
            g.drawString(text, tagX + 3, tagY + 10);
            return tagX + tagWidth + 2;
        }
    }
}
