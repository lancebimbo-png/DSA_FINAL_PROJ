import java.util.Arrays;
import java.util.Comparator;
import java.util.NoSuchElementException;

public class Heap<T extends HeapItem> {
    private Object[] data; // plain array, doubles when full
    private int size;
    private final Comparator<T> cmp; // cmp.compare(a, b) < 0 means a goes nearer the top

    public Heap(Comparator<T> cmp) {
        if (cmp == null) {
            throw new IllegalArgumentException("Comparator cannot be null");
        }
        this.data = new Object[16];
        this.size = 0;
        this.cmp = cmp;
    }

    public void insert(T item) {
        if (item == null) {
            throw new IllegalArgumentException("Cannot insert null item");
        }
        if (item.getHeapIndex() != -1)
            throw new IllegalArgumentException("Item is already in a heap");
        if (size == data.length) {
            data = Arrays.copyOf(data, data.length * 2);
        }
        data[size] = item;
        item.setHeapIndex(size);
        size++;
        siftUp(size - 1);
    }

    @SuppressWarnings("unchecked")
    public T peek() {
        if (isEmpty()) {
            throw new NoSuchElementException("Heap is empty");
        }
        return (T) data[0];
    }

    @SuppressWarnings("unchecked")
    public T extractTop() {
        if (isEmpty()) {
            throw new NoSuchElementException("Heap is empty");
        }
        T top = (T) data[0];
        size--;
        if (size > 0) {
            data[0] = data[size];
            ((T) data[0]).setHeapIndex(0);
        }
        data[size] = null; // avoid loitering / memory leak
        top.setHeapIndex(-1);

        if (size > 0) {
            siftDown(0);
        }
        return top;
    }

    public void update(T item) {
        if (item == null)
            throw new IllegalArgumentException("Cannot update null item");
        int idx = item.getHeapIndex();
        if (idx < 0 || idx >= size || data[idx] != item) {
            throw new IllegalArgumentException("Item is not in the heap");
        }
        siftUp(idx);
        // Re-read index in case siftUp moved it (though siftDown won't move it if
        // siftUp did)
        siftDown(item.getHeapIndex());
    }

    @SuppressWarnings("unchecked")
    public void remove(T item) {
        if (item == null)
            throw new IllegalArgumentException("Cannot remove null item");
        int idx = item.getHeapIndex();
        if (idx < 0 || idx >= size || data[idx] != item) {
            throw new IllegalArgumentException("Item is not in the heap");
        }
        size--;
        if (idx == size) {
            // Removing the very last element; no swap or sift needed
            data[size] = null;
            item.setHeapIndex(-1);
            return;
        }

        T moved = (T) data[size];
        data[idx] = moved;
        moved.setHeapIndex(idx);
        data[size] = null;
        item.setHeapIndex(-1);

        update(moved);
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int size() {
        return size;
    }

    @SuppressWarnings("unchecked")
    private void siftUp(int i) {
        while (i > 0) {
            int parent = (i - 1) / 2;
            if (cmp.compare((T) data[i], (T) data[parent]) < 0) {
                swap(i, parent);
                i = parent;
            } else {
                break;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void siftDown(int i) {
        while (true) {
            int left = 2 * i + 1;
            int right = 2 * i + 2;
            int best = i;

            if (left < size && cmp.compare((T) data[left], (T) data[best]) < 0) {
                best = left;
            }
            if (right < size && cmp.compare((T) data[right], (T) data[best]) < 0) {
                best = right;
            }

            if (best != i) {
                swap(i, best);
                i = best;
            } else {
                break;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void swap(int i, int j) {
        T itemI = (T) data[i];
        T itemJ = (T) data[j];
        data[i] = itemJ;
        data[j] = itemI;
        itemJ.setHeapIndex(i);
        itemI.setHeapIndex(j);
    }
}