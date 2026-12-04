public interface HeapItem {
    int getHeapIndex();
    void setHeapIndex(int i);   // heap calls this every time an item moves
}