// Dijkstra.java: single-source shortest paths using the indexed Heap
public class Dijkstra {

    public static final long INF = Long.MAX_VALUE; // distance of an unreachable vertex

    // Heap entry for one vertex: its best known distance, predecessor, and heap
    // position.
    private static class VertexNode implements HeapItem {
        final int vertex;
        long dist = INF;
        int prev = -1;
        boolean settled = false; // true once its shortest distance is final
        private int heapIndex = -1; // -1 means "not in the heap"

        VertexNode(int vertex) {
            this.vertex = vertex;
        }

        @Override
        public int getHeapIndex() {
            return heapIndex;
        }

        @Override
        public void setHeapIndex(int i) {
            heapIndex = i;
        }
    }

    public static class Result {
        public final long[] dist; // dist[v] == INF means no route from the source
        public final int[] prev; // prev[v] = vertex before v on the shortest path, -1 if none
        private final int source;

        Result(int source, long[] dist, int[] prev) {
            this.source = source;
            this.dist = dist;
            this.prev = prev;
        }

        public boolean reachable(int v) {
            checkVertex(v);
            return dist[v] != INF;
        }

        private void checkVertex(int v) {
            if (v < 0 || v >= dist.length) {
                throw new IllegalArgumentException("Vertex out of range: " + v);
            }
        }

        // Vertices from the source to v, in order. Returns null if there is no route.
        public int[] pathTo(int v) {
            if (!reachable(v)) {
                return null;
            }
            int length = 1;
            for (int x = v; x != source; x = prev[x]) {
                length++;
            }
            int[] path = new int[length];
            int x = v;
            for (int i = length - 1; i >= 0; i--) { // fill from the back, since we walk v -> source
                path[i] = x;
                x = prev[x];
            }
            return path;
        }
    }

    public static Result run(Graph g, int source) {
        int n = g.vertexCount();
        if (source < 0 || source >= n) {
            throw new IllegalArgumentException("Source out of range: " + source);
        }

        VertexNode[] nodes = new VertexNode[n];
        for (int i = 0; i < n; i++) {
            nodes[i] = new VertexNode(i);
        }

        Heap<VertexNode> heap = new Heap<>((a, b) -> Long.compare(a.dist, b.dist));
        nodes[source].dist = 0;
        heap.insert(nodes[source]);

        while (!heap.isEmpty()) {
            VertexNode u = heap.extractTop(); // closest unsettled vertex
            u.settled = true;

            for (Graph.Edge e = g.firstEdge(u.vertex); e != null; e = e.next) {
                VertexNode v = nodes[e.to];
                if (v.settled) {
                    continue;
                }
                long newDist = u.dist + e.weight;
                if (newDist < v.dist) {
                    v.dist = newDist; // change the key first...
                    v.prev = u.vertex;
                    if (v.getHeapIndex() == -1) {
                        heap.insert(v); // first time we reach v
                    } else {
                        heap.update(v); // ...then let the heap fix v's position
                    }
                }
            }
        }

        long[] dist = new long[n];
        int[] prev = new int[n];
        for (int i = 0; i < n; i++) {
            dist[i] = nodes[i].dist;
            prev[i] = nodes[i].prev;
        }
        return new Result(source, dist, prev);
    }
}