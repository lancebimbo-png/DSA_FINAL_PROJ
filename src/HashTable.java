// HashTable.java: separate chaining, int keys, resizes by doubling
public class HashTable<V> {

    private static class Node<V> {
        final int key;
        V value;
        Node<V> next;

        Node(int key, V value, Node<V> next) {
            this.key = key;
            this.value = value;
            this.next = next;
        }
    }

    private Node<V>[] buckets;
    private int size;
    private static final double MAX_LOAD = 0.75;

    @SuppressWarnings("unchecked")
    public HashTable() {
        this.buckets = (Node<V>[]) new Node[16];
        this.size = 0;
    }

    private int indexFor(int key, int capacity) {
        // Mask sign bit to avoid negative array indices on negative keys (including
        // Integer.MIN_VALUE)
        return (key & 0x7fffffff) % capacity;
    }

    public void put(int key, V value) {
        int idx = indexFor(key, buckets.length);
        for (Node<V> curr = buckets[idx]; curr != null; curr = curr.next) {
            if (curr.key == key) {
                curr.value = value;
                return;
            }
        }

        buckets[idx] = new Node<>(key, value, buckets[idx]);
        size++;

        if ((double) size / buckets.length > MAX_LOAD) {
            resize();
        }
    }

    public V get(int key) {
        int idx = indexFor(key, buckets.length);
        for (Node<V> curr = buckets[idx]; curr != null; curr = curr.next) {
            if (curr.key == key) {
                return curr.value;
            }
        }
        return null;
    }

    public boolean containsKey(int key) {
        int idx = indexFor(key, buckets.length);
        for (Node<V> curr = buckets[idx]; curr != null; curr = curr.next) {
            if (curr.key == key) {
                return true;
            }
        }
        return false;
    }

    public V remove(int key) {
        int idx = indexFor(key, buckets.length);
        Node<V> prev = null;
        Node<V> curr = buckets[idx];

        while (curr != null) {
            if (curr.key == key) {
                if (prev == null) {
                    buckets[idx] = curr.next;
                } else {
                    prev.next = curr.next;
                }
                size--;
                return curr.value;
            }
            prev = curr;
            curr = curr.next;
        }
        return null;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    @SuppressWarnings("unchecked")
    private void resize() {
        int newCapacity = buckets.length * 2;
        Node<V>[] newBuckets = (Node<V>[]) new Node[newCapacity];

        for (Node<V> head : buckets) {
            Node<V> curr = head;
            while (curr != null) {
                Node<V> next = curr.next;
                int newIdx = indexFor(curr.key, newCapacity);
                curr.next = newBuckets[newIdx];
                newBuckets[newIdx] = curr;
                curr = next;
            }
        }
        buckets = newBuckets;
    }
}