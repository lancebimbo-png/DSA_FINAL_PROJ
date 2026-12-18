// Trip.java: one unit driving along its route, used by the window to show where the
// unit is right now. Times are in game minutes. No Swing code here.
public class Trip {

    final int[] route; // places from the unit to the incident
    final int[] legMinutes; // legMinutes[i] = minutes from route[i] to route[i + 1]
    final double start; // game minute when the unit left
    final long total; // minutes for the whole route

    // Road times are copied now, when the unit leaves. If a road changes later, the
    // unit is already on its way and keeps driving at the old times.
    Trip(int[] route, Graph graph, double start) {
        this.route = route;
        this.start = start;
        this.legMinutes = new int[route.length - 1];
        long sum = 0;
        for (int i = 0; i < legMinutes.length; i++) {
            legMinutes[i] = graph.getWeight(route[i], route[i + 1]);
            sum += legMinutes[i];
        }
        this.total = sum;
    }

    boolean arrived(double now) {
        return now >= start + total;
    }

    // Minutes still to drive, rounded up: 2.1 minutes left shows as "ETA 3 min".
    long minutesLeft(double now) {
        return (long) Math.ceil(Math.max(0, start + total - now));
    }

    // Where the unit is, as one number: the whole part is the road it is on (road i
    // goes from route[i] to route[i + 1]) and the fraction is how far along it is.
    // Example: 1.25 = a quarter of the way along road 1. At the end it is
    // route.length - 1, meaning "at the last place".
    double position(double now) {
        double driven = Math.min(Math.max(now - start, 0), total); // keep it in 0..total
        for (int i = 0; i < legMinutes.length; i++) {
            if (driven < legMinutes[i]) { // still on road i (a 0-minute road is skipped)
                return i + driven / legMinutes[i];
            }
            driven -= legMinutes[i];
        }
        return route.length - 1;
    }
}
