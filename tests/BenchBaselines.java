// BenchBaselines.java: three from-scratch baselines using primitive arrays only.
// No java.util collections are used.
public class BenchBaselines {

    static final long INF = Long.MAX_VALUE;

    // O(V^2 + E) Dijkstra: adjacency arrays, plus a linear scan for the next vertex.
    static final class ArrayScanDijkstra {
        final int n;
        final int[] head;
        final int[] to;
        final int[] next;
        final int[] weight;
        int edgeCount;

        ArrayScanDijkstra(int n, int directedCapacity) {
            this.n = n;
            this.head = new int[n];
            for (int i = 0; i < n; i++) {
                head[i] = -1;
            }
            this.to = new int[directedCapacity];
            this.next = new int[directedCapacity];
            this.weight = new int[directedCapacity];
        }

        void addEdge(int u, int v, int w) {
            addDirected(u, v, w);
            addDirected(v, u, w);
        }

        private void addDirected(int u, int v, int w) {
            if (edgeCount >= to.length) {
                throw new IllegalStateException("Baseline edge capacity exceeded");
            }
            to[edgeCount] = v;
            weight[edgeCount] = w;
            next[edgeCount] = head[u];
            head[u] = edgeCount;
            edgeCount++;
        }

        long[] run(int source) {
            long[] dist = new long[n];
            boolean[] used = new boolean[n];
            for (int i = 0; i < n; i++) {
                dist[i] = INF;
            }
            dist[source] = 0L;

            for (int step = 0; step < n; step++) {
                int u = -1;
                for (int v = 0; v < n; v++) {
                    if (!used[v] && dist[v] != INF && (u == -1 || dist[v] < dist[u])) {
                        u = v;
                    }
                }
                if (u == -1) {
                    break;
                }
                used[u] = true;
                for (int e = head[u]; e != -1; e = next[e]) {
                    int v = to[e];
                    if (!used[v]) {
                        long candidate = dist[u] + weight[e];
                        if (candidate < dist[v]) {
                            dist[v] = candidate;
                        }
                    }
                }
            }
            return dist;
        }
    }

    // O(1) insert, O(N) extract-max by linear scan; severity desc, arrival asc.
    static final class UnsortedArrayMaxQueue {
        final int[] id;
        final int[] severity;
        final int[] arrival;
        int size;

        UnsortedArrayMaxQueue(int capacity) {
            this.id = new int[capacity];
            this.severity = new int[capacity];
            this.arrival = new int[capacity];
        }

        void insert(int requestId, int sev, int arr) {
            if (size >= id.length) {
                throw new IllegalStateException("Queue capacity exceeded");
            }
            id[size] = requestId;
            severity[size] = sev;
            arrival[size] = arr;
            size++;
        }

        boolean isEmpty() {
            return size == 0;
        }

        // Writes the extracted record into out[0..2]; no allocation per extract.
        boolean extractMax(int[] out) {
            if (size == 0) {
                return false;
            }
            int best = 0;
            for (int i = 1; i < size; i++) {
                if (severity[i] > severity[best]
                        || (severity[i] == severity[best] && arrival[i] < arrival[best])) {
                    best = i;
                }
            }
            out[0] = id[best];
            out[1] = severity[best];
            out[2] = arrival[best];

            int last = size - 1;
            id[best] = id[last];
            severity[best] = severity[last];
            arrival[best] = arrival[last];
            size--;
            return true;
        }
    }

    // O(N) get by linear search over parallel arrays.
    static final class LinearLookupArray {
        final int[] key;
        final int[] value;
        int size;

        LinearLookupArray(int capacity) {
            this.key = new int[capacity];
            this.value = new int[capacity];
        }

        void put(int k, int v) {
            if (size >= key.length) {
                throw new IllegalStateException("Lookup capacity exceeded");
            }
            key[size] = k;
            value[size] = v;
            size++;
        }

        int get(int k) {
            for (int i = 0; i < size; i++) {
                if (key[i] == k) {
                    return value[i];
                }
            }
            return -1;
        }
    }

    static ArrayScanDijkstra dijkstraFor(BenchData.GraphData data) {
        ArrayScanDijkstra b = new ArrayScanDijkstra(data.vertexCount, 2 * data.edgeCount());
        for (int i = 0; i < data.edgeCount(); i++) {
            b.addEdge(data.edgeU[i], data.edgeV[i], data.edgeWeight[i]);
        }
        return b;
    }
}
