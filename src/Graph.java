// Graph.java: undirected weighted graph, adjacency list of linked Edge nodes
public class Graph {

    // One directed half of a road. Each road is stored twice: u->v in adj[u], v->u in adj[v].
    static class Edge {
        final int to;
        int weight;
        Edge next;

        Edge(int to, int weight, Edge next) {
            this.to = to;
            this.weight = weight;
            this.next = next;
        }
    }

    private final Edge[] adj;      // adj[u] = head of u's edge list
    private final int vertexCount;
    private int edgeCount;         // counts each road once

    public Graph(int vertexCount) {
        if (vertexCount < 0) {
            throw new IllegalArgumentException("Vertex count cannot be negative");
        }
        this.vertexCount = vertexCount;
        this.adj = new Edge[vertexCount];
        this.edgeCount = 0;
    }

    public int vertexCount() {
        return vertexCount;
    }

    public int edgeCount() {
        return edgeCount;
    }

    // Adds a road between u and v. Returns false (no change) if it already exists.
    public boolean addEdge(int u, int v, int w) {
        checkVertex(u);
        checkVertex(v);
        if (u == v) {
            throw new IllegalArgumentException("Self-loops are not allowed");
        }
        if (w < 0) {
            throw new IllegalArgumentException("Negative weight: " + w);
        }
        if (find(u, v) != null) {
            return false;
        }
        adj[u] = new Edge(v, w, adj[u]);   // push new head onto u's list
        adj[v] = new Edge(u, w, adj[v]);   // and the mirror edge onto v's list
        edgeCount++;
        return true;
    }

    // Changes the weight of an existing road in both directions. Returns false if absent.
    public boolean updateWeight(int u, int v, int w) {
        checkVertex(u);
        checkVertex(v);
        if (w < 0) {
            throw new IllegalArgumentException("Negative weight: " + w);
        }
        Edge forward = find(u, v);
        Edge backward = find(v, u);
        if (forward == null || backward == null) {
            return false;
        }
        forward.weight = w;
        backward.weight = w;
        return true;
    }

    // Removes the road in both directions. Returns false if absent.
    public boolean removeEdge(int u, int v) {
        checkVertex(u);
        checkVertex(v);
        if (!removeDirected(u, v)) {
            return false;
        }
        removeDirected(v, u);
        edgeCount--;
        return true;
    }

    public boolean hasEdge(int u, int v) {
        checkVertex(u);
        checkVertex(v);
        return find(u, v) != null;
    }

    // Returns the weight, or -1 if there is no such road.
    public int getWeight(int u, int v) {
        checkVertex(u);
        checkVertex(v);
        Edge e = find(u, v);
        return e == null ? -1 : e.weight;
    }

    // Head of u's edge list. Walk it with: for (Edge e = g.firstEdge(u); e != null; e = e.next)
    Edge firstEdge(int u) {
        checkVertex(u);
        return adj[u];
    }

    private void checkVertex(int u) {
        if (u < 0 || u >= vertexCount) {
            throw new IllegalArgumentException("Vertex out of range: " + u);
        }
    }

    // Walks u's list looking for an edge to v. Returns null if none.
    private Edge find(int u, int v) {
        for (Edge e = adj[u]; e != null; e = e.next) {
            if (e.to == v) {
                return e;
            }
        }
        return null;
    }

    // Unlinks the edge u->v from u's list only. Returns false if it was not there.
    private boolean removeDirected(int u, int v) {
        Edge prev = null;
        Edge curr = adj[u];
        while (curr != null) {
            if (curr.to == v) {
                if (prev == null) {
                    adj[u] = curr.next;      // removing the head
                } else {
                    prev.next = curr.next;   // removing a middle or tail edge
                }
                return true;
            }
            prev = curr;
            curr = curr.next;
        }
        return false;
    }
}