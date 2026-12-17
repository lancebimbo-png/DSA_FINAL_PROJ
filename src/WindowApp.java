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
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;

// WindowApp.java: a window with a drawn map and buttons.
// Like Main, it only shows things; every action is a call to Dispatcher.
public class WindowApp extends JFrame {

    private final Graph graph = Town.buildGraph();
    private final Dispatcher dispatcher = new Dispatcher(graph);
    private int nextId = Town.FIRST_INCIDENT_ID;
    private int[] lastRoute = null; // route of the last dispatch, drawn in green

    private final JComboBox<String> placeBox = new JComboBox<>(Town.PLACE);
    private final JComboBox<Integer> severityBox = new JComboBox<>(new Integer[] { 1, 2, 3, 4, 5 });
    private final JComboBox<String> roadBox = new JComboBox<>();
    private final JSpinner minutesBox = new JSpinner(new SpinnerNumberModel(10, 0, 999, 1));
    private final DefaultListModel<Row> rows = new DefaultListModel<>();
    private final JList<Row> incidentList = new JList<>(rows);
    private final JLabel status = new JLabel("Click a place on the map, then press Report.");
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

    // A button's work: does something and returns the message for the status line.
    private interface Action {
        String run();
    }

    public static void main(String[] args) {
        // Swing windows must be created on Swing's own thread.
        SwingUtilities.invokeLater(() -> new WindowApp().setVisible(true));
    }

    WindowApp() {
        super("Emergency Dispatch");
        Town.addUnits(dispatcher);
        for (int[] r : Town.ROADS) {
            roadBox.addItem(Town.PLACE[r[0]] + " - " + Town.PLACE[r[1]]);
        }
        status.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));

        JPanel side = new JPanel(new BorderLayout(0, 8));
        side.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        side.setPreferredSize(new Dimension(370, 0));
        side.add(new JScrollPane(incidentList), BorderLayout.CENTER);
        side.add(buildControls(), BorderLayout.SOUTH);

        add(map, BorderLayout.CENTER);
        add(side, BorderLayout.EAST);
        add(status, BorderLayout.SOUTH);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        pack();
        setLocationRelativeTo(null); // center on the screen
    }

    // ---------- buttons ----------

    private JPanel buildControls() {
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 6)); // two columns, as many rows as needed
        p.add(new JLabel("Place"));
        p.add(placeBox);
        p.add(new JLabel("Severity (5 = critical)"));
        p.add(severityBox);
        p.add(button("Report", this::report));
        p.add(button("Dispatch next", this::dispatch));

        p.add(new JLabel("Selected incident:"));
        p.add(button("Change severity", () -> {
            int id = selectedId();
            dispatcher.changeSeverity(id, severity());
            return "Incident #" + id + " now has severity " + severity();
        }));
        p.add(button("Complete", () -> {
            Unit u = dispatcher.completeIncident(selectedId());
            return u.type + " #" + u.id + " is free at " + Town.PLACE[u.location];
        }));
        p.add(button("Cancel", () -> {
            int id = selectedId();
            dispatcher.cancelIncident(id);
            return "Incident #" + id + " cancelled";
        }));
        p.add(new JLabel("If unreachable:"));
        p.add(button("Retry", () -> {
            int id = selectedId();
            dispatcher.retryIncident(id);
            return "Incident #" + id + " is back in the queue";
        }));

        p.add(new JLabel("Road"));
        p.add(roadBox);
        p.add(new JLabel("Minutes"));
        p.add(minutesBox);
        p.add(button("Set time / reopen", () -> setRoad((Integer) minutesBox.getValue())));
        p.add(button("Close road", () -> setRoad(-1)));
        return p;
    }

    // Makes a button that runs the action, then shows its message and redraws everything.
    private JButton button(String text, Action action) {
        JButton b = new JButton(text);
        b.addActionListener(e -> {
            lastRoute = null; // only the newest dispatch keeps its route on the map
            try {
                status.setText(action.run());
            } catch (IllegalArgumentException | IllegalStateException ex) {
                status.setText("Not possible: " + ex.getMessage());
            }
            refresh();
        });
        return b;
    }

    private String report() {
        int place = placeBox.getSelectedIndex();
        dispatcher.reportIncident(nextId, severity(), place);
        return "Reported incident #" + nextId++ + " at " + Town.PLACE[place];
    }

    private String dispatch() {
        Dispatcher.DispatchResult r = dispatcher.dispatchNext();
        switch (r.kind) {
            case ASSIGNED:
                lastRoute = r.path;
                return "Sent " + r.unit.type + " #" + r.unit.id + " to #" + r.incident.id + ": "
                        + Town.routeText(r.path) + " (" + r.travelTime + " min)";
            case NO_ROUTE:
                return "Incident #" + r.incident.id + ": NO ROUTE from any free unit";
            case NO_FREE_UNITS:
                return "Incident #" + r.incident.id + " is waiting: no free units";
            default:
                return "No queued incidents";
        }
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

    // Rebuilds the incident list (keeping the selection) and redraws the map.
    private void refresh() {
        Row selected = incidentList.getSelectedValue();
        rows.clear();
        for (int id = Town.FIRST_INCIDENT_ID; id < nextId; id++) {
            Incident inc = dispatcher.getIncident(id);
            if (inc != null) { // null = completed or cancelled
                rows.addElement(new Row(id, Town.incidentText(inc)));
                if (selected != null && selected.id == id) {
                    incidentList.setSelectedIndex(rows.size() - 1);
                }
            }
        }
        map.repaint();
    }

    // ---------- map ----------

    private class MapPanel extends JPanel {
        private static final int BOX_WIDTH = 130;
        private static final int BOX_HEIGHT = 30;

        MapPanel() {
            setPreferredSize(new Dimension(720, 600));
            setBackground(Color.WHITE);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    for (int p = 0; p < Town.PLACE.length; p++) {
                        if (Math.abs(e.getX() - x(p)) <= BOX_WIDTH / 2
                                && Math.abs(e.getY() - y(p)) <= BOX_HEIGHT / 2) {
                            placeBox.setSelectedIndex(p);
                            repaint();
                        }
                    }
                }
            });
            placeBox.addActionListener(e -> repaint()); // the selected place has a thick border
        }

        // Center of a place in pixels. It depends on the panel size, so the map stretches.
        private int x(int place) {
            return 100 + Town.COL[place] * (getWidth() - 200) / 2; // 3 columns = 2 gaps
        }

        private int y(int place) {
            return 50 + Town.ROW[place] * (getHeight() - 140) / 3; // 4 rows = 3 gaps
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));

            for (int[] r : Town.ROADS) {
                drawRoad(g, r[0], r[1]);
            }
            for (int p = 0; p < Town.PLACE.length; p++) {
                drawPlace(g, p);
            }
            g.setColor(Color.DARK_GRAY);
            g.drawString("Blue = free unit    Gray = busy unit    Red = incident    "
                    + "Green = last route    Dashed = closed", 20, getHeight() - 12);
        }

        private void drawRoad(Graphics2D g, int a, int b) {
            int minutes = graph.getWeight(a, b); // -1 means the road is closed
            if (minutes == -1) {
                g.setColor(Color.LIGHT_GRAY);
                g.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0,
                        new float[] { 6, 6 }, 0)); // 6 pixels on, 6 pixels off
            } else if (onLastRoute(a, b)) {
                g.setColor(new Color(0, 150, 70));
                g.setStroke(new BasicStroke(6));
            } else {
                g.setColor(Color.GRAY);
                g.setStroke(new BasicStroke(2));
            }
            g.drawLine(x(a), y(a), x(b), y(b));

            String label = minutes == -1 ? "closed" : minutes + " min";
            int midX = (x(a) + x(b)) / 2;
            int midY = (y(a) + y(b)) / 2;
            int width = g.getFontMetrics().stringWidth(label);
            g.setColor(Color.WHITE); // white box so the line does not cross the text
            g.fillRect(midX - width / 2 - 3, midY - 9, width + 6, 18);
            g.setColor(Color.BLACK);
            g.drawString(label, midX - width / 2, midY + 5);
        }

        // True if a and b are next to each other on the last route, in either direction.
        private boolean onLastRoute(int a, int b) {
            if (lastRoute == null) {
                return false;
            }
            for (int i = 0; i + 1 < lastRoute.length; i++) {
                int from = lastRoute[i];
                int to = lastRoute[i + 1];
                if ((from == a && to == b) || (from == b && to == a)) {
                    return true;
                }
            }
            return false;
        }

        private void drawPlace(Graphics2D g, int p) {
            int left = x(p) - BOX_WIDTH / 2;
            int top = y(p) - BOX_HEIGHT / 2;
            g.setColor(new Color(255, 244, 214));
            g.fillRect(left, top, BOX_WIDTH, BOX_HEIGHT);
            g.setColor(Color.BLACK);
            g.setStroke(new BasicStroke(p == placeBox.getSelectedIndex() ? 3 : 1));
            g.drawRect(left, top, BOX_WIDTH, BOX_HEIGHT);
            int width = g.getFontMetrics().stringWidth(Town.PLACE[p]);
            g.drawString(Town.PLACE[p], x(p) - width / 2, y(p) + 5);

            String markers = Town.markers(dispatcher, p, nextId);
            if (markers.isEmpty()) {
                return;
            }
            int tagX = left;
            for (String m : markers.split(" ")) {
                char kind = m.charAt(0); // 'U' free unit, 'u' busy unit, '!' incident
                g.setColor(kind == 'U' ? new Color(30, 90, 200) : kind == 'u' ? Color.GRAY
                        : new Color(200, 30, 30));
                int tagWidth = g.getFontMetrics().stringWidth(m) + 8;
                g.fillRect(tagX, top + BOX_HEIGHT + 3, tagWidth, 18);
                g.setColor(Color.WHITE);
                g.drawString(m, tagX + 4, top + BOX_HEIGHT + 17);
                tagX += tagWidth + 3;
            }
        }
    }
}
