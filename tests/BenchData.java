import java.util.Random;

// BenchData.java: seeded synthetic inputs shared by the benchmark and baselines.
// Only java.util.Random is used; no java.util collections appear here.
public class BenchData {

    static final long GRAPH_SEED = 211L;
    static final long INCIDENT_SEED = 212L;
    static final long LOOKUP_SEED = 213L;

    static final int LOOKUP_COUNT = 10000;
    static final int PRESENT_LOOKUP_PERCENT = 80;

    // Odd multiplier: i -> base + i*M is a permutation modulo 2^32, so ids are unique.
    private static final int ID_MULTIPLIER = 1103515245;
    private static final int WEIGHT_MIN = 1;
    private static final int WEIGHT_SPAN = 20;

    static final class GraphData {
        final int vertexCount;
        final int[] edgeU;
        final int[] edgeV;
        final int[] edgeWeight;

        GraphData(int vertexCount, int[] edgeU, int[] edgeV, int[] edgeWeight) {
            this.vertexCount = vertexCount;
            this.edgeU = edgeU;
            this.edgeV = edgeV;
            this.edgeWeight = edgeWeight;
        }

        int edgeCount() {
            return edgeU.length;
        }
    }

    static final class IncidentData {
        final int[] id;
        final int[] severity;
        final int[] location;

        IncidentData(int[] id, int[] severity, int[] location) {
            this.id = id;
            this.severity = severity;
            this.location = location;
        }

        int size() {
            return id.length;
        }
    }

    static final class LookupData {
        final int[] key;
        final int[] value;
        final int[] queryKey;

        LookupData(int[] key, int[] value, int[] queryKey) {
            this.key = key;
            this.value = value;
            this.queryKey = queryKey;
        }

        int size() {
            return key.length;
        }
    }

    // Stores undirected edges once (u < v), deduped with the project HashTable.
    private static final class EdgeBuilder {
        private final int n;
        private final int[] u;
        private final int[] v;
        private final int[] w;
        private final HashTable<Boolean> seen = new HashTable<>();
        int count;

        EdgeBuilder(int n, int capacity) {
            this.n = n;
            this.u = new int[capacity];
            this.v = new int[capacity];
            this.w = new int[capacity];
        }

        boolean add(int a, int b, int weight) {
            if (a == b) {
                return false;
            }
            if (a > b) {
                int t = a;
                a = b;
                b = t;
            }
            // Safe for the benchmark sizes (n <= 20000 gives key < 4*10^8).
            int key = a * n + b;
            if (seen.containsKey(key)) {
                return false;
            }
            seen.put(key, Boolean.TRUE);
            u[count] = a;
            v[count] = b;
            w[count] = weight;
            count++;
            return true;
        }
    }

    // Random connected sparse graph: a spanning chain plus random edges to about 3V.
    static GraphData graph(int vertexCount) {
        if (vertexCount < 2) {
            throw new IllegalArgumentException("Need at least two vertices");
        }
        long maxPairs = (long) vertexCount * (vertexCount - 1) / 2;
        int target = (int) Math.min(3L * vertexCount, maxPairs);

        Random rnd = new Random(GRAPH_SEED + vertexCount);
        EdgeBuilder builder = new EdgeBuilder(vertexCount, target);

        // Spanning chain guarantees connectivity.
        for (int i = 0; i < vertexCount - 1; i++) {
            builder.add(i, i + 1, randomWeight(rnd));
        }

        while (builder.count < target) {
            int a = rnd.nextInt(vertexCount);
            int b = rnd.nextInt(vertexCount);
            builder.add(a, b, randomWeight(rnd));
        }

        return new GraphData(vertexCount, builder.u, builder.v, builder.w);
    }

    // Random incidents: severity 1-5, random location, arrival order = array index.
    static IncidentData incidents(int requestCount, int vertexCount) {
        if (requestCount < 0) {
            throw new IllegalArgumentException("Request count cannot be negative");
        }
        Random rnd = new Random(INCIDENT_SEED + requestCount);
        int base = rnd.nextInt();
        int locationBound = Math.max(1, vertexCount);

        int[] id = new int[requestCount];
        int[] severity = new int[requestCount];
        int[] location = new int[requestCount];
        for (int i = 0; i < requestCount; i++) {
            id[i] = base + i * ID_MULTIPLIER;
            severity[i] = 1 + rnd.nextInt(5);
            location[i] = rnd.nextInt(locationBound);
        }
        return new IncidentData(id, severity, location);
    }

    // Unique entity ids and a fixed set of 10,000 present/absent lookup keys.
    static LookupData lookup(int entityCount) {
        if (entityCount < 0) {
            throw new IllegalArgumentException("Entity count cannot be negative");
        }
        Random rnd = new Random(LOOKUP_SEED + entityCount);
        int base = rnd.nextInt();

        int[] key = new int[entityCount];
        int[] value = new int[entityCount];
        for (int i = 0; i < entityCount; i++) {
            key[i] = base + i * ID_MULTIPLIER;
            value[i] = i + 1; // never -1, so -1 can mean "absent"
        }

        int[] queryKey = new int[LOOKUP_COUNT];
        int absent = 0;
        for (int q = 0; q < LOOKUP_COUNT; q++) {
            boolean present = entityCount > 0 && rnd.nextInt(100) < PRESENT_LOOKUP_PERCENT;
            if (present) {
                queryKey[q] = key[rnd.nextInt(entityCount)];
            } else {
                // Indices >= entityCount are outside the stored set (permutation is bijective).
                queryKey[q] = base + (entityCount + absent) * ID_MULTIPLIER;
                absent++;
            }
        }
        return new LookupData(key, value, queryKey);
    }

    private static int randomWeight(Random rnd) {
        return WEIGHT_MIN + rnd.nextInt(WEIGHT_SPAN);
    }
}
