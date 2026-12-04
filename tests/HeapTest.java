import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Random;

public class HeapTest {

    // ---------------------------------------------------------------
    // Test item: mutable key, unique id, and the heap position index.
    // ---------------------------------------------------------------
    static final class TestItem implements HeapItem {
        int key;
        final int id;
        int heapIndex = -1;

        TestItem(int key, int id) {
            this.key = key;
            this.id = id;
        }

        @Override
        public int getHeapIndex() {
            return heapIndex;
        }

        @Override
        public void setHeapIndex(int i) {
            heapIndex = i;
        }

        @Override
        public String toString() {
            return "(" + key + "," + id + ")";
        }
    }

    static final Comparator<TestItem> BY_KEY = (a, b) -> Integer.compare(a.key, b.key);

    static final Comparator<TestItem> BY_KEY_ID = (a, b) -> {
        int c = Integer.compare(a.key, b.key);
        return c != 0 ? c : Integer.compare(a.id, b.id);
    };

    static final Comparator<TestItem> ALL_EQUAL = (a, b) -> 0;

    static final Comparator<TestItem> REVERSE_KEY_ID = (a, b) -> {
        int c = Integer.compare(b.key, a.key);
        return c != 0 ? c : Integer.compare(a.id, b.id);
    };

    // ---------------------------------------------------------------
    // Reflection helpers (tests only; src is untouched).
    // ---------------------------------------------------------------
    private static final Field DATA_FIELD;
    private static final Field SIZE_FIELD;

    static {
        try {
            DATA_FIELD = Heap.class.getDeclaredField("data");
            DATA_FIELD.setAccessible(true);
            SIZE_FIELD = Heap.class.getDeclaredField("size");
            SIZE_FIELD.setAccessible(true);
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static Object[] dataOf(Heap<?> heap) throws Exception {
        return (Object[]) DATA_FIELD.get(heap);
    }

    private static int sizeOf(Heap<?> heap) throws Exception {
        return SIZE_FIELD.getInt(heap);
    }

    private static int capacityOf(Heap<?> heap) throws Exception {
        return dataOf(heap).length;
    }

    // ---------------------------------------------------------------
    // Assertions and test runner.
    // ---------------------------------------------------------------
    @FunctionalInterface
    private interface Test {
        void run() throws Exception;
    }

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        run("empty heap peek/extract", HeapTest::testEmptyHeap);
        run("empty after extracting all", HeapTest::testEmptiedByExtraction);
        run("empty after removing all", HeapTest::testEmptiedByRemoval);
        run("single element peek/extract/reinsert", HeapTest::testSingleElement);
        run("null comparator and null insert", HeapTest::testNullConstructorAndInsert);
        run("null update/remove consistency", HeapTest::testNullUpdateRemoveConsistency);
        run("distinct-key order after shuffle", HeapTest::testDistinctKeyOrder);
        run("duplicate keys without tie-break", HeapTest::testDuplicateKeysNoTieBreak);
        run("duplicate keys with tie-break", HeapTest::testTieBreakOrder);
        run("duplicate min keys at root", HeapTest::testDuplicateMinKeysAtRoot);
        run("remove one of several equal keys", HeapTest::testRemoveOneOfEqualKeys);
        run("update one duplicate key", HeapTest::testUpdateOneDuplicateKey);
        run("all-equal comparator", HeapTest::testAllEqualComparator);
        run("reverse comparator", HeapTest::testReverseComparator);
        run("update: increase root key", HeapTest::testIncreaseRootKey);
        run("update: decrease leaf key", HeapTest::testDecreaseLeafKey);
        run("update: increase middle key multilevel", HeapTest::testIncreaseMiddleKeyMultilevel);
        run("update: decrease middle key multilevel", HeapTest::testDecreaseMiddleKeyMultilevel);
        run("update: unchanged key does not move", HeapTest::testUpdateUnchangedKey);
        run("update: key equal to parent/child", HeapTest::testUpdateToEqualKey);
        run("update then remove", HeapTest::testUpdateThenRemove);
        run("update then extract all", HeapTest::testUpdateThenExtractAll);
        run("invalid update rejected", HeapTest::testInvalidUpdate);
        run("remove root", HeapTest::testRemoveRoot);
        run("remove last", HeapTest::testRemoveLast);
        run("remove middle with sift down", HeapTest::testRemoveMiddleSiftDown);
        run("remove middle with sift up", HeapTest::testRemoveMiddleSiftUp);
        run("remove middle without sift", HeapTest::testRemoveMiddleNoSift);
        run("remove boundary sizes (1 and 2)", HeapTest::testRemoveBoundarySizes);
        run("invalid remove rejected", HeapTest::testInvalidRemove);
        run("remove all in random order and reinsert", HeapTest::testRemoveAllRandomOrder);
        run("growth thresholds 16/17/33/1000", HeapTest::testGrowthThresholds);
        run("growth after removals and interleaving", HeapTest::testGrowthAfterRemovalsAndInterleaving);
        run("fuzz: unique keys", HeapTest::testFuzzUniqueKeys);
        run("fuzz: duplicate keys", HeapTest::testFuzzDuplicateKeys);
        run("index invariant after every operation", HeapTest::testIndexInvariantAfterEveryOperation);
        run("duplicate object insertion rejected", HeapTest::testDuplicateObjectInsertion);

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void run(String name, Test test) {
        try {
            test.run();
            passed++;
            System.out.println("PASS " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("FAIL " + name + " - " + t);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void checkSame(Object expected, Object actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + ": expected " + expected + " but was " + actual);
        }
    }

    private static void checkThrows(Class<? extends Throwable> type, Test action, String message) {
        try {
            action.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) {
                return;
            }
            throw new AssertionError(message + ": expected " + type.getSimpleName()
                    + " but got " + t.getClass().getSimpleName(), t);
        }
        throw new AssertionError(message + ": expected " + type.getSimpleName()
                + " but nothing was thrown");
    }

    // ---------------------------------------------------------------
    // Invariant checker: index, heap order, and cleared slots.
    // ---------------------------------------------------------------
    private static void checkInvariants(Heap<TestItem> heap, Comparator<TestItem> cmp) throws Exception {
        int size = sizeOf(heap);
        Object[] data = dataOf(heap);

        check(heap.size() == size, "size() disagrees with internal size");
        check(heap.isEmpty() == (size == 0), "isEmpty() disagrees with size");
        check(size >= 0 && size <= data.length, "internal size outside array bounds");

        for (int i = 0; i < size; i++) {
            check(data[i] != null, "null item in live slot " + i);
            TestItem item = (TestItem) data[i];
            check(item.getHeapIndex() == i,
                    "index mismatch at slot " + i + ": " + item + " says " + item.getHeapIndex());
        }

        for (int i = size; i < data.length; i++) {
            check(data[i] == null, "stale reference at slot " + i + ": " + data[i]);
        }

        for (int i = 1; i < size; i++) {
            int parent = (i - 1) / 2;
            TestItem p = (TestItem) data[parent];
            TestItem c = (TestItem) data[i];
            check(cmp.compare(p, c) <= 0,
                    "heap order violated: parent " + p + " > child " + c);
        }

        if (size > 0) {
            checkSame(data[0], heap.peek(), "peek() is not data[0]");
        }
    }

    // ---------------------------------------------------------------
    // Helpers.
    // ---------------------------------------------------------------
    private static Heap<TestItem> heap(Comparator<TestItem> cmp) {
        return new Heap<>(cmp);
    }

    private static List<TestItem> insertAll(Heap<TestItem> heap, Comparator<TestItem> cmp, int... keys)
            throws Exception {
        List<TestItem> items = new ArrayList<>();
        for (int i = 0; i < keys.length; i++) {
            TestItem item = new TestItem(keys[i], i);
            heap.insert(item);
            items.add(item);
            checkInvariants(heap, cmp);
        }
        return items;
    }

    private static List<TestItem> extractAll(Heap<TestItem> heap, Comparator<TestItem> cmp) throws Exception {
        List<TestItem> out = new ArrayList<>();
        while (!heap.isEmpty()) {
            TestItem item = heap.extractTop();
            check(item.getHeapIndex() == -1, "extracted item still has index " + item.getHeapIndex());
            out.add(item);
            checkInvariants(heap, cmp);
        }
        return out;
    }

    private static void checkSortedBy(List<TestItem> items, Comparator<TestItem> cmp) {
        for (int i = 1; i < items.size(); i++) {
            check(cmp.compare(items.get(i - 1), items.get(i)) <= 0,
                    "not sorted at " + (i - 1) + ": " + items.get(i - 1) + " > " + items.get(i));
        }
    }

    private static TestItem findByKey(List<TestItem> items, int key) {
        for (TestItem item : items) {
            if (item.key == key) {
                return item;
            }
        }
        throw new AssertionError("no item with key " + key);
    }

    private static void removeIdentity(List<TestItem> list, TestItem item) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == item) {
                list.remove(i);
                return;
            }
        }
        throw new AssertionError("item not in model: " + item);
    }

    private static TestItem minBy(List<TestItem> items, Comparator<TestItem> cmp) {
        TestItem best = null;
        for (TestItem item : items) {
            if (best == null || cmp.compare(item, best) < 0) {
                best = item;
            }
        }
        return best;
    }

    private static int minKey(List<TestItem> items) {
        int min = Integer.MAX_VALUE;
        for (TestItem item : items) {
            if (item.key < min) {
                min = item.key;
            }
        }
        return min;
    }

    // ---------------------------------------------------------------
    // Tests.
    // ---------------------------------------------------------------
    private static void testEmptyHeap() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        check(h.isEmpty(), "new heap should be empty");
        check(h.size() == 0, "new heap size should be 0");
        checkThrows(NoSuchElementException.class, () -> h.peek(), "peek on empty heap");
        checkThrows(NoSuchElementException.class, () -> h.extractTop(), "extract on empty heap");
        checkInvariants(h, BY_KEY_ID);

        TestItem item = new TestItem(1, 1);
        h.insert(item);
        check(h.size() == 1, "insert after empty failed");
        checkSame(item, h.peek(), "peek after insert");
        checkInvariants(h, BY_KEY_ID);
    }

    private static void testEmptiedByExtraction() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        insertAll(h, BY_KEY_ID, 3, 1, 2);
        extractAll(h, BY_KEY_ID);
        check(h.isEmpty(), "heap should be empty after extracting all");
        checkThrows(NoSuchElementException.class, () -> h.peek(), "peek after all extracted");
        checkThrows(NoSuchElementException.class, () -> h.extractTop(), "extract after all extracted");
        TestItem item = new TestItem(9, 9);
        h.insert(item);
        checkSame(item, h.extractTop(), "insert after empty extract");
        check(h.isEmpty(), "heap should be empty again");
    }

    private static void testEmptiedByRemoval() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 3, 1, 2);
        for (TestItem item : items) {
            h.remove(item);
            check(item.getHeapIndex() == -1, "removed item index should be -1");
            checkInvariants(h, BY_KEY_ID);
        }
        check(h.isEmpty(), "heap should be empty after removals");
        checkThrows(NoSuchElementException.class, () -> h.peek(), "peek after all removed");
        checkThrows(NoSuchElementException.class, () -> h.extractTop(), "extract after all removed");
        TestItem reinserted = items.get(0);
        h.insert(reinserted);
        checkSame(reinserted, h.extractTop(), "reinsert removed item");
        check(reinserted.getHeapIndex() == -1, "reinserted item index after extract");
    }

    private static void testSingleElement() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        TestItem item = new TestItem(42, 1);
        h.insert(item);
        checkSame(item, h.peek(), "single element peek");
        checkSame(item, h.extractTop(), "single element extract");
        check(item.getHeapIndex() == -1, "single element extracted index");
        check(h.isEmpty(), "single extract should empty heap");
        checkThrows(NoSuchElementException.class, () -> h.extractTop(),
                "second extract from single-element heap");
        h.insert(item);
        checkSame(item, h.extractTop(), "reinsert same instance after extract");
    }

    private static void testNullConstructorAndInsert() throws Exception {
        checkThrows(IllegalArgumentException.class, () -> new Heap<TestItem>(null), "null comparator");
        Heap<TestItem> h = heap(BY_KEY_ID);
        checkThrows(IllegalArgumentException.class, () -> h.insert(null), "insert null");
        check(h.isEmpty(), "failed null insert must not change heap");
    }

    private static void testNullUpdateRemoveConsistency() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        h.insert(new TestItem(1, 1));
        checkThrows(IllegalArgumentException.class, () -> h.update(null), "update null");
        checkThrows(IllegalArgumentException.class, () -> h.remove(null), "remove null");
        checkInvariants(h, BY_KEY_ID);
    }

    private static void testDistinctKeyOrder() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<Integer> keys = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            keys.add(i);
        }
        java.util.Collections.shuffle(keys, new Random(7));

        List<TestItem> inserted = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            TestItem item = new TestItem(keys.get(i), i);
            h.insert(item);
            inserted.add(item);
            checkInvariants(h, BY_KEY_ID);
        }

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        check(out.size() == 100, "distinct-key extract count");
        checkSortedBy(out, BY_KEY_ID);
        for (int i = 0; i < 100; i++) {
            check(out.get(i).key == i, "expected ascending key " + i + " but got " + out.get(i));
        }

        List<TestItem> remaining = new ArrayList<>(inserted);
        for (TestItem item : out) {
            removeIdentity(remaining, item);
        }
        check(remaining.isEmpty(), "distinct-key extract lost or duplicated items");
    }

    private static void testDuplicateKeysNoTieBreak() throws Exception {
        Heap<TestItem> h = heap(BY_KEY);
        Random rnd = new Random(8);
        List<TestItem> inserted = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            TestItem item = new TestItem(rnd.nextInt(5), i);
            h.insert(item);
            inserted.add(item);
            checkInvariants(h, BY_KEY);
        }

        List<TestItem> out = extractAll(h, BY_KEY);
        check(out.size() == inserted.size(), "duplicate-key extract count");
        checkSortedBy(out, BY_KEY);

        List<TestItem> remaining = new ArrayList<>(inserted);
        for (TestItem item : out) {
            removeIdentity(remaining, item);
        }
        check(remaining.isEmpty(), "duplicate-key extract lost or duplicated items");
    }

    private static void testTieBreakOrder() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        Random rnd = new Random(9);
        List<TestItem> inserted = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            TestItem item = new TestItem(rnd.nextInt(5), i);
            h.insert(item);
            inserted.add(item);
            checkInvariants(h, BY_KEY_ID);
        }

        List<TestItem> expected = new ArrayList<>(inserted);
        expected.sort(BY_KEY_ID);
        List<TestItem> out = extractAll(h, BY_KEY_ID);
        check(out.size() == expected.size(), "tie-break extract count");
        for (int i = 0; i < expected.size(); i++) {
            checkSame(expected.get(i), out.get(i), "tie-break order at " + i);
        }
    }

    private static void testDuplicateMinKeysAtRoot() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> inserted = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            TestItem item = new TestItem(0, i);
            h.insert(item);
            inserted.add(item);
        }
        for (int i = 0; i < 10; i++) {
            TestItem item = new TestItem(10 + i, 100 + i);
            h.insert(item);
            inserted.add(item);
        }
        checkInvariants(h, BY_KEY_ID);

        int zerosLeft = 5;
        while (!h.isEmpty()) {
            TestItem top = h.peek();
            if (zerosLeft > 0) {
                check(top.key == 0, "peek should key 0 while zeros remain, was " + top);
            } else {
                check(top.key > 0, "peek should be > 0 after zeros are gone, was " + top);
            }
            TestItem out = h.extractTop();
            if (out.key == 0) {
                zerosLeft--;
            }
            check(out.getHeapIndex() == -1, "duplicate-min extracted index");
            removeIdentity(inserted, out);
            checkInvariants(h, BY_KEY_ID);
        }
        check(zerosLeft == 0, "did not extract all zero-key items");
        check(inserted.isEmpty(), "duplicate-min test lost or duplicated items");
    }

    private static void testRemoveOneOfEqualKeys() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        TestItem a = new TestItem(5, 1);
        TestItem b = new TestItem(5, 2);
        TestItem c = new TestItem(5, 3);
        h.insert(a);
        h.insert(b);
        h.insert(c);

        h.remove(b);
        check(b.getHeapIndex() == -1, "removed duplicate index");
        check(a.getHeapIndex() >= 0 && c.getHeapIndex() >= 0, "remaining duplicates lost their index");
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        check(out.size() == 2, "remove one duplicate count");
        checkSame(a, out.get(0), "first remaining duplicate");
        checkSame(c, out.get(1), "second remaining duplicate");
    }

    private static void testUpdateOneDuplicateKey() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        TestItem a = new TestItem(5, 1);
        TestItem b = new TestItem(5, 2);
        TestItem c = new TestItem(5, 3);
        h.insert(a);
        h.insert(b);
        h.insert(c);

        b.key = 1;
        h.update(b);
        c.key = 10;
        h.update(c);
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        checkSame(b, out.get(0), "updated smaller duplicate first");
        checkSame(a, out.get(1), "unchanged duplicate second");
        checkSame(c, out.get(2), "updated larger duplicate last");
    }

    private static void testAllEqualComparator() throws Exception {
        Heap<TestItem> h = heap(ALL_EQUAL);
        List<TestItem> inserted = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            TestItem item = new TestItem(i, i);
            h.insert(item);
            inserted.add(item);
            checkInvariants(h, ALL_EQUAL);
        }

        List<TestItem> out = extractAll(h, ALL_EQUAL);
        check(out.size() == 100, "all-equal extract count");
        List<TestItem> remaining = new ArrayList<>(inserted);
        for (TestItem item : out) {
            removeIdentity(remaining, item);
        }
        check(remaining.isEmpty(), "all-equal extract lost or duplicated items");
    }

    private static void testReverseComparator() throws Exception {
        Heap<TestItem> h = heap(REVERSE_KEY_ID);
        insertAll(h, REVERSE_KEY_ID, 10, 20, 30, 40, 50, 60, 70);
        List<TestItem> out = extractAll(h, REVERSE_KEY_ID);
        checkSortedBy(out, REVERSE_KEY_ID);
        int[] expected = {70, 60, 50, 40, 30, 20, 10};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "reverse comparator order at " + i);
        }
    }

    private static void testIncreaseRootKey() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 10, 20, 30, 40, 50, 60, 70);
        TestItem root = items.get(0);
        root.key = 100;
        h.update(root);
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        int[] expected = {20, 30, 40, 50, 60, 70, 100};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "increase-root order at " + i);
        }
    }

    private static void testDecreaseLeafKey() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 10, 20, 30, 40, 50, 60, 70);
        TestItem leaf = items.get(6);
        leaf.key = 5;
        h.update(leaf);
        check(leaf.getHeapIndex() == 0,
                "decreased leaf should become root, index is " + leaf.getHeapIndex());
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        int[] expected = {5, 10, 20, 30, 40, 50, 60};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "decrease-leaf order at " + i);
        }
    }

    private static void testIncreaseMiddleKeyMultilevel() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID,
                10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120, 130, 140, 150);
        TestItem middle = items.get(1); // key 20
        middle.key = 1000;
        h.update(middle);
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        int[] expected = {10, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120, 130, 140, 150, 1000};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "increase-middle order at " + i);
        }
    }

    private static void testDecreaseMiddleKeyMultilevel() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID,
                10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120, 130, 140, 150);
        TestItem middle = items.get(5); // key 60
        middle.key = 5;
        h.update(middle);
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        int[] expected = {5, 10, 20, 30, 40, 50, 70, 80, 90, 100, 110, 120, 130, 140, 150};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "decrease-middle order at " + i);
        }
    }

    private static void testUpdateUnchangedKey() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 30, 10, 20, 50, 40, 70, 60);
        int[] before = new int[items.size()];
        for (int i = 0; i < items.size(); i++) {
            before[i] = items.get(i).getHeapIndex();
        }

        for (TestItem item : items) {
            h.update(item);
        }
        for (int i = 0; i < items.size(); i++) {
            check(items.get(i).getHeapIndex() == before[i],
                    "unchanged update moved " + items.get(i));
        }
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        checkSortedBy(out, BY_KEY_ID);
    }

    private static void testUpdateToEqualKey() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 10, 20, 30);
        TestItem middle = items.get(1);
        middle.key = 10;
        h.update(middle);
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        checkSame(items.get(0), out.get(0), "equal-key first");
        checkSame(middle, out.get(1), "equal-key second");
        checkSame(items.get(2), out.get(2), "equal-key third");
    }

    private static void testUpdateThenRemove() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 10, 20, 30, 40, 50, 60, 70);
        TestItem twenty = findByKey(items, 20);
        twenty.key = 5;
        h.update(twenty);
        h.remove(twenty);
        check(twenty.getHeapIndex() == -1, "updated-then-removed item index");
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        int[] expected = {10, 30, 40, 50, 60, 70};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "update-then-remove order at " + i);
        }
    }

    private static void testUpdateThenExtractAll() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 10, 20, 30, 40, 50, 60, 70);
        TestItem forty = findByKey(items, 40);
        forty.key = 1;
        h.update(forty);
        TestItem twenty = findByKey(items, 20);
        twenty.key = 100;
        h.update(twenty);
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        int[] expected = {1, 10, 30, 50, 60, 70, 100};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "update-then-extract order at " + i);
        }
    }

    private static void testInvalidUpdate() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 10, 20, 30);
        TestItem extracted = h.extractTop();
        checkThrows(IllegalArgumentException.class, () -> h.update(extracted), "update extracted item");
        checkInvariants(h, BY_KEY_ID);

        TestItem removed = items.get(2);
        h.remove(removed);
        checkThrows(IllegalArgumentException.class, () -> h.update(removed), "update removed item");
        checkInvariants(h, BY_KEY_ID);

        TestItem foreign = new TestItem(999, 999);
        foreign.setHeapIndex(0);
        checkThrows(IllegalArgumentException.class, () -> h.update(foreign),
                "update foreign item with forged valid index");
        foreign.setHeapIndex(-2);
        checkThrows(IllegalArgumentException.class, () -> h.update(foreign),
                "update item with negative index");
        foreign.setHeapIndex(h.size());
        checkThrows(IllegalArgumentException.class, () -> h.update(foreign),
                "update item with index equal to size");
        checkInvariants(h, BY_KEY_ID);
    }

    private static void testRemoveRoot() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 10, 20, 30, 40, 50, 60, 70);
        TestItem root = items.get(0);
        h.remove(root);
        check(root.getHeapIndex() == -1, "removed root index");
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        int[] expected = {20, 30, 40, 50, 60, 70};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "remove-root order at " + i);
        }
    }

    private static void testRemoveLast() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 10, 20, 30, 40, 50, 60, 70);
        int[] before = new int[items.size()];
        for (int i = 0; i < items.size(); i++) {
            before[i] = items.get(i).getHeapIndex();
        }

        TestItem last = items.get(6);
        h.remove(last);
        check(last.getHeapIndex() == -1, "removed last index");
        for (int i = 0; i < 6; i++) {
            check(items.get(i).getHeapIndex() == before[i],
                    "removing last moved " + items.get(i));
        }
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        int[] expected = {10, 20, 30, 40, 50, 60};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "remove-last order at " + i);
        }
    }

    private static void testRemoveMiddleSiftDown() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 10, 20, 30, 40, 50, 60, 70);
        TestItem twenty = findByKey(items, 20);
        h.remove(twenty);
        check(twenty.getHeapIndex() == -1, "removed middle (sift down) index");
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        int[] expected = {10, 30, 40, 50, 60, 70};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "remove-middle sift-down order at " + i);
        }
    }

    private static void testRemoveMiddleSiftUp() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 5, 100, 6, 150, 110, 7, 8);
        TestItem hundredFifty = findByKey(items, 150);
        h.remove(hundredFifty);
        check(hundredFifty.getHeapIndex() == -1, "removed middle (sift up) index");
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        int[] expected = {5, 6, 7, 8, 100, 110};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "remove-middle sift-up order at " + i);
        }
    }

    private static void testRemoveMiddleNoSift() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 10, 15, 20, 40, 50, 60, 25);
        int[] before = new int[items.size()];
        for (int i = 0; i < items.size(); i++) {
            before[i] = items.get(i).getHeapIndex();
        }

        TestItem twenty = findByKey(items, 20);
        TestItem last = findByKey(items, 25);
        h.remove(twenty);
        check(twenty.getHeapIndex() == -1, "removed middle (no sift) index");
        check(last.getHeapIndex() == 2, "moved last should land at index 2");
        for (int i = 0; i < items.size(); i++) {
            TestItem item = items.get(i);
            if (item == twenty || item == last) {
                continue;
            }
            check(item.getHeapIndex() == before[i], "unexpected move for " + item);
        }
        checkInvariants(h, BY_KEY_ID);

        List<TestItem> out = extractAll(h, BY_KEY_ID);
        int[] expected = {10, 15, 25, 40, 50, 60};
        for (int i = 0; i < expected.length; i++) {
            check(out.get(i).key == expected[i], "remove-middle no-sift order at " + i);
        }
    }

    private static void testRemoveBoundarySizes() throws Exception {
        Heap<TestItem> onlyHeap = heap(BY_KEY_ID);
        TestItem only = new TestItem(5, 1);
        onlyHeap.insert(only);
        onlyHeap.remove(only);
        check(only.getHeapIndex() == -1, "remove only item index");
        check(onlyHeap.isEmpty(), "remove only item should empty heap");
        checkThrows(NoSuchElementException.class, () -> onlyHeap.extractTop(),
                "extract after removing only item");
        checkInvariants(onlyHeap, BY_KEY_ID);

        Heap<TestItem> rootHeap = heap(BY_KEY_ID);
        TestItem a = new TestItem(10, 1);
        TestItem b = new TestItem(20, 2);
        rootHeap.insert(a);
        rootHeap.insert(b);
        rootHeap.remove(a);
        check(a.getHeapIndex() == -1, "size-2 root removal index");
        checkSame(b, rootHeap.peek(), "size-2 root removal should leave b");
        check(b.getHeapIndex() == 0, "size-2 remaining item should be at root");
        checkInvariants(rootHeap, BY_KEY_ID);

        Heap<TestItem> lastHeap = heap(BY_KEY_ID);
        TestItem c = new TestItem(10, 1);
        TestItem d = new TestItem(20, 2);
        lastHeap.insert(c);
        lastHeap.insert(d);
        lastHeap.remove(d);
        check(d.getHeapIndex() == -1, "size-2 last removal index");
        checkSame(c, lastHeap.peek(), "size-2 last removal should leave c");
        check(c.getHeapIndex() == 0, "size-2 root should stay at index 0");
        checkInvariants(lastHeap, BY_KEY_ID);
    }

    private static void testInvalidRemove() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = insertAll(h, BY_KEY_ID, 10, 20, 30);
        TestItem removed = items.get(0);
        h.remove(removed);
        checkThrows(IllegalArgumentException.class, () -> h.remove(removed), "remove same item twice");
        checkInvariants(h, BY_KEY_ID);

        TestItem extracted = h.extractTop();
        checkThrows(IllegalArgumentException.class, () -> h.remove(extracted), "remove after extraction");
        checkInvariants(h, BY_KEY_ID);

        TestItem foreign = new TestItem(999, 999);
        foreign.setHeapIndex(0);
        checkThrows(IllegalArgumentException.class, () -> h.remove(foreign),
                "remove foreign item with forged index");
        checkInvariants(h, BY_KEY_ID);
    }

    private static void testRemoveAllRandomOrder() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            TestItem item = new TestItem(i * 3, i);
            h.insert(item);
            items.add(item);
        }
        java.util.Collections.shuffle(items, new Random(31));

        for (TestItem item : items) {
            h.remove(item);
            check(item.getHeapIndex() == -1, "random removal index for " + item);
            checkInvariants(h, BY_KEY_ID);
        }
        check(h.isEmpty(), "heap should be empty after removing all in random order");

        for (TestItem item : items) {
            h.insert(item);
            checkInvariants(h, BY_KEY_ID);
        }
        List<TestItem> out = extractAll(h, BY_KEY_ID);
        check(out.size() == 100, "reinserted extract count");
        checkSortedBy(out, BY_KEY_ID);
        for (int i = 0; i < 100; i++) {
            check(out.get(i).key == i * 3, "reinserted order at " + i);
        }
    }

    private static void testGrowthThresholds() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        for (int i = 0; i < 16; i++) {
            h.insert(new TestItem(i, i));
            checkInvariants(h, BY_KEY_ID);
        }
        check(capacityOf(h) == 16, "capacity before 17th insert should be 16, was " + capacityOf(h));

        h.insert(new TestItem(16, 16));
        check(capacityOf(h) == 32, "capacity after 17th insert should be 32, was " + capacityOf(h));
        checkInvariants(h, BY_KEY_ID);

        for (int i = 17; i < 33; i++) {
            h.insert(new TestItem(i, i));
        }
        check(h.size() == 33, "size after 33 inserts");
        check(capacityOf(h) == 64, "capacity after 33rd insert should be 64, was " + capacityOf(h));
        checkInvariants(h, BY_KEY_ID);

        Heap<TestItem> big = heap(BY_KEY_ID);
        for (int i = 0; i < 1000; i++) {
            big.insert(new TestItem((i * 37) % 1000, i));
        }
        check(big.size() == 1000, "size for 1000 inserts");
        check(capacityOf(big) >= 1000, "capacity for 1000 inserts, was " + capacityOf(big));
        List<TestItem> out = extractAll(big, BY_KEY_ID);
        check(out.size() == 1000, "extract count for 1000 items");
        checkSortedBy(out, BY_KEY_ID);

        Heap<TestItem> growNoMove = heap(BY_KEY_ID);
        List<TestItem> first16 = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            TestItem item = new TestItem(i, i);
            growNoMove.insert(item);
            first16.add(item);
        }
        int[] before = new int[16];
        for (int i = 0; i < 16; i++) {
            before[i] = first16.get(i).getHeapIndex();
        }
        growNoMove.insert(new TestItem(1000, 1000));
        for (int i = 0; i < 16; i++) {
            check(first16.get(i).getHeapIndex() == before[i],
                    "growth insert moved existing item " + first16.get(i));
        }
        checkInvariants(growNoMove, BY_KEY_ID);
    }

    private static void testGrowthAfterRemovalsAndInterleaving() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            TestItem item = new TestItem(i, i);
            h.insert(item);
            items.add(item);
        }
        check(capacityOf(h) == 32, "capacity after 20 inserts should be 32");
        for (int i = 0; i < 15; i++) {
            h.remove(items.get(i));
            checkInvariants(h, BY_KEY_ID);
        }
        check(h.size() == 5, "size after removing 15 of 20");

        for (int i = 0; i < 15; i++) {
            TestItem item = new TestItem(100 + i, 100 + i);
            h.insert(item);
            checkInvariants(h, BY_KEY_ID);
        }
        check(h.size() == 20, "size after refilling to 20");
        check(capacityOf(h) == 32, "capacity should not shrink after removals");

        for (int i = 0; i < 13; i++) {
            TestItem item = new TestItem(200 + i, 200 + i);
            h.insert(item);
            checkInvariants(h, BY_KEY_ID);
        }
        check(h.size() == 33, "size after crossing capacity");
        check(capacityOf(h) == 64, "capacity after crossing 32 should be 64");
        List<TestItem> out = extractAll(h, BY_KEY_ID);
        check(out.size() == 33, "extract count after growth/removal test");
        checkSortedBy(out, BY_KEY_ID);

        Heap<TestItem> interleaved = heap(BY_KEY_ID);
        List<TestItem> live = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            TestItem item = new TestItem(i, i);
            interleaved.insert(item);
            live.add(item);
        }
        for (int i = 0; i < 8; i++) {
            TestItem top = interleaved.extractTop();
            removeIdentity(live, top);
        }
        for (int i = 0; i < 8; i++) {
            TestItem item = new TestItem(100 + i, 100 + i);
            interleaved.insert(item);
            live.add(item);
        }
        check(interleaved.size() == 16, "interleaved size before growth");
        check(capacityOf(interleaved) == 16, "interleaved capacity should still be 16");
        interleaved.insert(new TestItem(108, 108));
        check(interleaved.size() == 17, "interleaved size after growth insert");
        check(capacityOf(interleaved) == 32, "interleaved capacity after growth should be 32");
        checkInvariants(interleaved, BY_KEY_ID);
    }

    private static void testFuzzUniqueKeys() throws Exception {
        Comparator<TestItem> cmp = BY_KEY_ID;
        Heap<TestItem> h = heap(cmp);
        List<TestItem> model = new ArrayList<>();
        Random rnd = new Random(12345);
        int nextId = 0;

        for (int step = 0; step < 3000; step++) {
            int op = rnd.nextInt(100);
            if (model.isEmpty() || op < 40) {
                TestItem item = new TestItem(rnd.nextInt(100), nextId++);
                h.insert(item);
                model.add(item);
            } else if (op < 60) {
                TestItem expected = minBy(model, cmp);
                TestItem actual = h.extractTop();
                checkSame(expected, actual, "fuzz extract at step " + step);
                check(actual.getHeapIndex() == -1, "fuzz extracted index at step " + step);
                removeIdentity(model, actual);
            } else if (op < 80) {
                TestItem item = model.get(rnd.nextInt(model.size()));
                item.key = rnd.nextInt(100);
                h.update(item);
            } else if (op < 95) {
                TestItem item = model.get(rnd.nextInt(model.size()));
                h.remove(item);
                check(item.getHeapIndex() == -1, "fuzz removed index at step " + step);
                removeIdentity(model, item);
            } else {
                TestItem expected = minBy(model, cmp);
                checkSame(expected, h.peek(), "fuzz peek at step " + step);
            }

            check(h.size() == model.size(), "fuzz size at step " + step);
            if (model.isEmpty()) {
                check(h.isEmpty(), "fuzz heap should be empty at step " + step);
                checkThrows(NoSuchElementException.class, () -> h.peek(),
                        "fuzz empty peek at step " + step);
            } else {
                checkSame(minBy(model, cmp), h.peek(), "fuzz min at step " + step);
            }
            checkInvariants(h, cmp);
        }

        List<TestItem> expected = new ArrayList<>(model);
        expected.sort(cmp);
        List<TestItem> out = extractAll(h, cmp);
        check(out.size() == expected.size(), "fuzz final extract count");
        for (int i = 0; i < expected.size(); i++) {
            checkSame(expected.get(i), out.get(i), "fuzz final order at " + i);
        }
    }

    private static void testFuzzDuplicateKeys() throws Exception {
        Comparator<TestItem> cmp = BY_KEY;
        Heap<TestItem> h = heap(cmp);
        List<TestItem> model = new ArrayList<>();
        Random rnd = new Random(54321);
        int nextId = 0;

        for (int step = 0; step < 2000; step++) {
            int op = rnd.nextInt(100);
            if (model.isEmpty() || op < 40) {
                TestItem item = new TestItem(rnd.nextInt(10), nextId++);
                h.insert(item);
                model.add(item);
            } else if (op < 60) {
                int expectedMin = minKey(model);
                TestItem actual = h.extractTop();
                check(actual.key == expectedMin, "fuzz-duplicate extract key at step " + step);
                check(actual.getHeapIndex() == -1, "fuzz-duplicate extracted index at step " + step);
                removeIdentity(model, actual);
            } else if (op < 80) {
                TestItem item = model.get(rnd.nextInt(model.size()));
                item.key = rnd.nextInt(10);
                h.update(item);
            } else if (op < 95) {
                TestItem item = model.get(rnd.nextInt(model.size()));
                h.remove(item);
                check(item.getHeapIndex() == -1, "fuzz-duplicate removed index at step " + step);
                removeIdentity(model, item);
            } else {
                check(h.peek().key == minKey(model), "fuzz-duplicate peek at step " + step);
            }

            check(h.size() == model.size(), "fuzz-duplicate size at step " + step);
            if (model.isEmpty()) {
                check(h.isEmpty(), "fuzz-duplicate heap should be empty at step " + step);
            } else {
                check(h.peek().key == minKey(model), "fuzz-duplicate min at step " + step);
            }
            checkInvariants(h, cmp);
        }

        List<TestItem> out = extractAll(h, cmp);
        check(out.size() == model.size(), "fuzz-duplicate final extract count");
        checkSortedBy(out, cmp);
        List<TestItem> remaining = new ArrayList<>(model);
        for (TestItem item : out) {
            removeIdentity(remaining, item);
        }
        check(remaining.isEmpty(), "fuzz-duplicate lost or duplicated items");
    }

    private static void testIndexInvariantAfterEveryOperation() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        List<TestItem> items = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            TestItem item = new TestItem(i, i);
            h.insert(item);
            items.add(item);
            checkInvariants(h, BY_KEY_ID);
        }

        items.get(5).key = -1;
        h.update(items.get(5));
        checkInvariants(h, BY_KEY_ID);

        items.get(10).key = 100;
        h.update(items.get(10));
        checkInvariants(h, BY_KEY_ID);

        h.remove(items.get(5));
        checkInvariants(h, BY_KEY_ID);
        h.remove(items.get(0));
        checkInvariants(h, BY_KEY_ID);
        h.remove(items.get(19));
        checkInvariants(h, BY_KEY_ID);

        h.extractTop();
        checkInvariants(h, BY_KEY_ID);

        TestItem foreign = new TestItem(999, 999);
        foreign.setHeapIndex(0);
        checkThrows(IllegalArgumentException.class, () -> h.update(foreign),
                "invariant test: invalid update");
        checkInvariants(h, BY_KEY_ID);
        checkThrows(IllegalArgumentException.class, () -> h.remove(foreign),
                "invariant test: invalid remove");
        checkInvariants(h, BY_KEY_ID);

        while (h.size() < 40) {
            int key = 200 + h.size();
            TestItem item = new TestItem(key, key);
            h.insert(item);
            checkInvariants(h, BY_KEY_ID);
        }

        extractAll(h, BY_KEY_ID);
        checkInvariants(h, BY_KEY_ID);
    }

    private static void testDuplicateObjectInsertion() throws Exception {
        Heap<TestItem> h = heap(BY_KEY_ID);
        TestItem item = new TestItem(5, 1);
        h.insert(item);
        checkThrows(IllegalArgumentException.class, () -> h.insert(item),
                "insert same instance twice");
        check(h.size() == 1, "duplicate insert should not change size");
        checkInvariants(h, BY_KEY_ID);

        Heap<TestItem> first = heap(BY_KEY_ID);
        TestItem shared = new TestItem(7, 2);
        first.insert(shared);
        Heap<TestItem> second = heap(BY_KEY_ID);
        checkThrows(IllegalArgumentException.class, () -> second.insert(shared),
                "insert item already owned by another heap");
        check(second.isEmpty(), "second heap should stay empty");
        checkInvariants(first, BY_KEY_ID);
    }
}
