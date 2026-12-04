import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Random;

public class HashTableTest {

    // ---------------------------------------------------------------
    // Reflection helpers (tests only; src is untouched).
    // ---------------------------------------------------------------
    private static final Field BUCKETS_FIELD;
    private static final Field SIZE_FIELD;
    private static final Class<?> NODE_CLASS;
    private static final Field KEY_FIELD;
    private static final Field VALUE_FIELD;
    private static final Field NEXT_FIELD;

    static {
        try {
            BUCKETS_FIELD = HashTable.class.getDeclaredField("buckets");
            BUCKETS_FIELD.setAccessible(true);
            SIZE_FIELD = HashTable.class.getDeclaredField("size");
            SIZE_FIELD.setAccessible(true);
            NODE_CLASS = Class.forName("HashTable$Node");
            KEY_FIELD = NODE_CLASS.getDeclaredField("key");
            KEY_FIELD.setAccessible(true);
            VALUE_FIELD = NODE_CLASS.getDeclaredField("value");
            VALUE_FIELD.setAccessible(true);
            NEXT_FIELD = NODE_CLASS.getDeclaredField("next");
            NEXT_FIELD.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static Object[] bucketsOf(HashTable<?> table) throws Exception {
        return (Object[]) BUCKETS_FIELD.get(table);
    }

    private static int sizeOf(HashTable<?> table) throws Exception {
        return SIZE_FIELD.getInt(table);
    }

    private static int capacityOf(HashTable<?> table) throws Exception {
        return bucketsOf(table).length;
    }

    private static int keyOf(Object node) throws Exception {
        return KEY_FIELD.getInt(node);
    }

    private static Object valueOf(Object node) throws Exception {
        return VALUE_FIELD.get(node);
    }

    private static Object nextOf(Object node) throws Exception {
        return NEXT_FIELD.get(node);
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
        run("empty table basics", HashTableTest::testEmptyTableBasics);
        run("single put/get", HashTableTest::testSinglePutGet);
        run("put replacement", HashTableTest::testPutReplacement);
        run("replacement does not resize", HashTableTest::testReplacementDoesNotResize);
        run("null values", HashTableTest::testNullValues);
        run("collision retrieval", HashTableTest::testCollisionRetrieval);
        run("chain insertion order", HashTableTest::testChainInsertionOrder);
        run("collision replacement", HashTableTest::testCollisionReplacement);
        run("collision remove head/middle/tail", HashTableTest::testCollisionRemoveHeadMiddleTail);
        run("remove only node", HashTableTest::testRemoveOnlyNode);
        run("remove absent key", HashTableTest::testRemoveAbsentKey);
        run("negative keys", HashTableTest::testNegativeKeys);
        run("min and max value keys", HashTableTest::testMinAndMaxValueKeys);
        run("negative collision chain", HashTableTest::testNegativeCollisionChain);
        run("min/max survive resizes", HashTableTest::testMinMaxSurviveResizes);
        run("exact threshold 16", HashTableTest::testExactThreshold16);
        run("exact threshold 32", HashTableTest::testExactThreshold32);
        run("exact threshold 64", HashTableTest::testExactThreshold64);
        run("exact threshold 128", HashTableTest::testExactThreshold128);
        run("resize preserves all values", HashTableTest::testResizePreservesAllValues);
        run("multi-resize reachability", HashTableTest::testMultiResizeReachability);
        run("resize rehashes negative keys", HashTableTest::testResizeRehashesNegativeKeys);
        run("chain integrity after resize", HashTableTest::testChainIntegrityAfterResize);
        run("remove all and reinsert", HashTableTest::testRemoveAllAndReinsert);
        run("size and isEmpty", HashTableTest::testSizeAndIsEmpty);
        run("duplicate key across resizes", HashTableTest::testDuplicateKeyAcrossResizes);
        run("zero vs min value keys", HashTableTest::testZeroVsMinValueKeys);
        run("fuzz: small key range", HashTableTest::testFuzzSmallRange);
        run("fuzz: wide keys and growth", HashTableTest::testFuzzWideKeysGrowth);
        run("fuzz: clustered keys", HashTableTest::testFuzzClusteredKeys);
        run("invariant after every operation", HashTableTest::testInvariantAfterEveryOperation);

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

    private static void checkEquals(Object expected, Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + ": expected " + expected + " but was " + actual);
        }
    }

    // ---------------------------------------------------------------
    // Invariant checker: bucket placement, chain shape, size, load.
    // ---------------------------------------------------------------
    private static void checkInvariants(HashTable<?> table) throws Exception {
        int size = sizeOf(table);
        Object[] buckets = bucketsOf(table);
        int capacity = buckets.length;

        check(table.size() == size, "size() disagrees with internal size");
        check(table.isEmpty() == (size == 0), "isEmpty() disagrees with size");
        check(capacity >= 16, "capacity should be at least 16, was " + capacity);
        check((capacity & (capacity - 1)) == 0,
                "capacity should be a power of two, was " + capacity);
        check(size * 4 <= capacity * 3,
                "load factor above 0.75: size=" + size + ", capacity=" + capacity);

        HashMap<Integer, Boolean> seen = new HashMap<>();
        int counted = 0;
        for (int i = 0; i < capacity; i++) {
            Object node = buckets[i];
            int chainLength = 0;
            while (node != null) {
                check(chainLength <= size, "cycle or overlong chain in bucket " + i);
                int key = keyOf(node);
                check((key & 0x7fffffff) % capacity == i,
                        "key " + key + " stored in wrong bucket " + i);
                check(!seen.containsKey(key), "duplicate key " + key + " in table");
                seen.put(key, Boolean.TRUE);
                counted++;
                chainLength++;
                node = nextOf(node);
            }
        }
        check(counted == size, "node count " + counted + " disagrees with size " + size);
    }

    // ---------------------------------------------------------------
    // Helpers.
    // ---------------------------------------------------------------
    private static void putRange(HashTable<String> table, int from, int toInclusive) {
        for (int key = from; key <= toInclusive; key++) {
            table.put(key, "v" + key);
        }
    }

    private static void verifyRange(HashTable<String> table, int from, int toInclusive) {
        for (int key = from; key <= toInclusive; key++) {
            check(table.containsKey(key), "missing key " + key);
            checkEquals("v" + key, table.get(key), "value at key " + key);
        }
    }

    private static List<Integer> chainKeys(HashTable<?> table, int bucketIndex) throws Exception {
        List<Integer> keys = new ArrayList<>();
        Object node = bucketsOf(table)[bucketIndex];
        while (node != null) {
            keys.add(keyOf(node));
            node = nextOf(node);
        }
        return keys;
    }

    private static int bucketIndexContaining(HashTable<?> table, int key) throws Exception {
        Object[] buckets = bucketsOf(table);
        for (int i = 0; i < buckets.length; i++) {
            Object node = buckets[i];
            while (node != null) {
                if (keyOf(node) == key) {
                    return i;
                }
                node = nextOf(node);
            }
        }
        throw new AssertionError("key " + key + " not found in table");
    }

    private static void checkChain(List<Integer> actual, int... expected) {
        check(actual.size() == expected.length,
                "chain length: expected " + expected.length + " but was " + actual);
        for (int i = 0; i < expected.length; i++) {
            check(actual.get(i).intValue() == expected[i],
                    "chain position " + i + ": expected " + expected[i] + " but was " + actual);
        }
    }

    // ---------------------------------------------------------------
    // Tests.
    // ---------------------------------------------------------------
    private static void testEmptyTableBasics() throws Exception {
        HashTable<String> table = new HashTable<>();
        check(table.size() == 0, "new table size should be 0");
        check(table.isEmpty(), "new table should be empty");
        check(!table.containsKey(0), "empty table should not contain key 0");
        checkSame(null, table.get(0), "get on empty table");
        checkSame(null, table.remove(0), "remove on empty table");
        check(table.size() == 0, "failed remove changed size");
        check(table.isEmpty(), "failed remove changed empty state");
        checkInvariants(table);
    }

    private static void testSinglePutGet() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(42, "answer");
        check(table.size() == 1, "size after single put");
        check(!table.isEmpty(), "table should not be empty after put");
        check(table.containsKey(42), "containsKey for inserted key");
        check(!table.containsKey(43), "containsKey for absent key");
        checkEquals("answer", table.get(42), "get inserted key");
        checkSame(null, table.get(43), "get absent key");
        checkInvariants(table);
    }

    private static void testPutReplacement() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(7, "first");
        table.put(7, "second");
        table.put(7, "third");
        check(table.size() == 1, "replacement should not increase size");
        checkEquals("third", table.get(7), "replacement should keep the last value");
        check(table.containsKey(7), "key should still be present after replacement");
        checkInvariants(table);
    }

    private static void testReplacementDoesNotResize() throws Exception {
        HashTable<String> table = new HashTable<>();
        putRange(table, 0, 11);
        check(table.size() == 12, "size before replacement check");
        check(capacityOf(table) == 16, "12 of 16 is exactly 0.75, no resize yet");

        for (int key = 0; key < 12; key++) {
            table.put(key, "new" + key);
        }
        check(table.size() == 12, "replacements should not change size");
        check(capacityOf(table) == 16, "replacements must not trigger resize");
        for (int key = 0; key < 12; key++) {
            checkEquals("new" + key, table.get(key), "replaced value at key " + key);
        }

        table.put(12, "v12");
        check(table.size() == 13, "size after one new key");
        check(capacityOf(table) == 32, "13th unique key must resize 16 -> 32");
        for (int key = 0; key < 12; key++) {
            checkEquals("new" + key, table.get(key), "value after resize at key " + key);
        }
        checkEquals("v12", table.get(12), "value of key that triggered resize");
        checkInvariants(table);
    }

    private static void testNullValues() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(5, null);
        check(table.size() == 1, "null value should still count as an entry");
        check(table.containsKey(5), "containsKey must be true for a null value");
        checkSame(null, table.get(5), "get should return the stored null");

        table.put(5, "x");
        checkEquals("x", table.get(5), "null value should be replaceable");
        table.put(5, null);
        checkSame(null, table.remove(5), "remove should return stored null");
        check(!table.containsKey(5), "removed null-valued key should be absent");
        check(table.size() == 0, "removed null-valued key should reduce size");
        checkInvariants(table);
    }

    private static void testCollisionRetrieval() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(0, "a");
        table.put(16, "b");
        table.put(32, "c");
        table.put(48, "d");
        check(table.size() == 4, "four colliding keys");
        check(capacityOf(table) == 16, "four keys should not resize");
        checkEquals("a", table.get(0), "value for key 0");
        checkEquals("b", table.get(16), "value for key 16");
        checkEquals("c", table.get(32), "value for key 32");
        checkEquals("d", table.get(48), "value for key 48");
        check(bucketIndexContaining(table, 0) == 0, "key 0 should be in bucket 0");
        check(bucketIndexContaining(table, 16) == 0, "key 16 should be in bucket 0");
        check(bucketIndexContaining(table, 32) == 0, "key 32 should be in bucket 0");
        check(bucketIndexContaining(table, 48) == 0, "key 48 should be in bucket 0");
        check(chainKeys(table, 0).size() == 4, "bucket 0 chain should have four nodes");
        checkInvariants(table);
    }

    private static void testChainInsertionOrder() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(0, "a");
        checkChain(chainKeys(table, 0), 0);
        table.put(16, "b");
        checkChain(chainKeys(table, 0), 16, 0);
        table.put(32, "c");
        checkChain(chainKeys(table, 0), 32, 16, 0);
        table.put(48, "d");
        checkChain(chainKeys(table, 0), 48, 32, 16, 0);
        checkInvariants(table);
    }

    private static void testCollisionReplacement() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(0, "a");
        table.put(16, "b");
        table.put(32, "c");
        table.put(16, "new-b");
        check(table.size() == 3, "collision replacement should not change size");
        checkEquals("new-b", table.get(16), "collision replacement value");
        checkEquals("a", table.get(0), "neighbor value after replacement");
        checkEquals("c", table.get(32), "neighbor value after replacement");
        checkChain(chainKeys(table, 0), 32, 16, 0);
        checkInvariants(table);
    }

    private static void testCollisionRemoveHeadMiddleTail() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(0, "a");
        table.put(16, "b");
        table.put(32, "c");
        table.put(48, "d");
        checkChain(chainKeys(table, 0), 48, 32, 16, 0);

        checkEquals("d", table.remove(48), "remove chain head value");
        checkChain(chainKeys(table, 0), 32, 16, 0);
        check(table.size() == 3, "size after head removal");

        checkEquals("b", table.remove(16), "remove chain middle value");
        checkChain(chainKeys(table, 0), 32, 0);
        check(table.size() == 2, "size after middle removal");

        checkEquals("a", table.remove(0), "remove chain tail value");
        checkChain(chainKeys(table, 0), 32);
        check(table.size() == 1, "size after tail removal");
        checkEquals("c", table.get(32), "remaining collision value");

        checkEquals("c", table.remove(32), "remove final chain node");
        checkChain(chainKeys(table, 0));
        check(table.isEmpty(), "table should be empty after removing entire chain");
        checkInvariants(table);
    }

    private static void testRemoveOnlyNode() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(5, "only");
        checkEquals("only", table.remove(5), "remove only node value");
        check(table.size() == 0, "remove only node size");
        check(table.isEmpty(), "remove only node should empty table");
        check(chainKeys(table, 5).isEmpty(), "bucket 5 should be empty");
        checkSame(null, table.get(5), "get after removing only node");
        checkSame(null, table.remove(5), "remove same key twice");
        checkInvariants(table);
    }

    private static void testRemoveAbsentKey() throws Exception {
        HashTable<String> table = new HashTable<>();
        putRange(table, 0, 5);
        checkSame(null, table.remove(100), "remove absent positive key");
        checkSame(null, table.remove(-100), "remove absent negative key");
        checkSame(null, table.remove(16), "remove absent colliding key");
        check(table.size() == 6, "absent removals must not change size");
        verifyRange(table, 0, 5);
        checkInvariants(table);
    }

    private static void testNegativeKeys() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(-1, "m1");
        table.put(-2, "m2");
        table.put(-16, "m16");
        table.put(-17, "m17");
        check(table.size() == 4, "negative key size");
        check(capacityOf(table) == 16, "negative keys should not resize yet");
        checkEquals("m1", table.get(-1), "value for key -1");
        checkEquals("m2", table.get(-2), "value for key -2");
        checkEquals("m16", table.get(-16), "value for key -16");
        checkEquals("m17", table.get(-17), "value for key -17");
        check(bucketIndexContaining(table, -1) == 15, "key -1 should map to bucket 15");
        check(bucketIndexContaining(table, -2) == 14, "key -2 should map to bucket 14");
        check(bucketIndexContaining(table, -16) == 0, "key -16 should map to bucket 0");
        check(bucketIndexContaining(table, -17) == 15, "key -17 should map to bucket 15");
        checkChain(chainKeys(table, 15), -17, -1);

        checkEquals("m1", table.remove(-1), "remove negative key -1");
        check(table.containsKey(-17), "colliding negative key should remain");
        checkEquals("m17", table.get(-17), "value after removing collision");
        checkEquals("m16", table.remove(-16), "remove negative key -16");
        check(table.size() == 2, "size after negative removals");
        checkInvariants(table);
    }

    private static void testMinAndMaxValueKeys() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(Integer.MIN_VALUE, "min");
        table.put(Integer.MAX_VALUE, "max");
        check(table.size() == 2, "min/max key size");
        check(table.containsKey(Integer.MIN_VALUE), "containsKey MIN_VALUE");
        check(table.containsKey(Integer.MAX_VALUE), "containsKey MAX_VALUE");
        checkEquals("min", table.get(Integer.MIN_VALUE), "get MIN_VALUE");
        checkEquals("max", table.get(Integer.MAX_VALUE), "get MAX_VALUE");
        check(bucketIndexContaining(table, Integer.MIN_VALUE) == 0,
                "MIN_VALUE should map to bucket 0");
        check(bucketIndexContaining(table, Integer.MAX_VALUE) == 15,
                "MAX_VALUE should map to bucket 15");
        checkEquals("min", table.remove(Integer.MIN_VALUE), "remove MIN_VALUE");
        check(table.containsKey(Integer.MAX_VALUE), "MAX_VALUE should remain");
        check(table.size() == 1, "size after removing MIN_VALUE");
        checkInvariants(table);
    }

    private static void testNegativeCollisionChain() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(-1, "minus-one");
        table.put(Integer.MAX_VALUE, "max");
        table.put(-17, "minus-seventeen");
        check(table.size() == 3, "negative collision size");
        check(bucketIndexContaining(table, -1) == 15, "-1 bucket");
        check(bucketIndexContaining(table, Integer.MAX_VALUE) == 15, "MAX_VALUE bucket");
        check(bucketIndexContaining(table, -17) == 15, "-17 bucket");
        checkChain(chainKeys(table, 15), -17, Integer.MAX_VALUE, -1);
        checkEquals("minus-one", table.get(-1), "get -1 with collisions");
        checkEquals("max", table.get(Integer.MAX_VALUE), "get MAX_VALUE with collisions");
        checkEquals("minus-seventeen", table.get(-17), "get -17 with collisions");

        checkEquals("max", table.remove(Integer.MAX_VALUE), "remove middle collision");
        check(table.containsKey(-1), "-1 should remain");
        check(table.containsKey(-17), "-17 should remain");
        checkChain(chainKeys(table, 15), -17, -1);
        checkInvariants(table);
    }

    private static void testMinMaxSurviveResizes() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(Integer.MIN_VALUE, "min");
        table.put(Integer.MAX_VALUE, "max");
        putRange(table, 1000, 1100);
        check(table.size() == 103, "size after min/max plus range");
        check(capacityOf(table) == 256, "103 keys should resize capacity to 256");
        checkEquals("min", table.get(Integer.MIN_VALUE), "MIN_VALUE after resizes");
        checkEquals("max", table.get(Integer.MAX_VALUE), "MAX_VALUE after resizes");
        check(bucketIndexContaining(table, Integer.MIN_VALUE) == 0,
                "MIN_VALUE should stay in bucket 0");
        check(bucketIndexContaining(table, Integer.MAX_VALUE) == 255,
                "MAX_VALUE should map to bucket 255 at capacity 256");
        verifyRange(table, 1000, 1100);
        checkInvariants(table);
    }

    private static void testExactThreshold16() throws Exception {
        HashTable<String> table = new HashTable<>();
        putRange(table, 0, 11);
        check(table.size() == 12, "size at 16-bucket threshold");
        check(capacityOf(table) == 16, "capacity should still be 16 at load 0.75");
        table.put(12, "v12");
        check(table.size() == 13, "size after crossing 16-bucket threshold");
        check(capacityOf(table) == 32, "capacity should be 32 after 13th insert");
        verifyRange(table, 0, 12);
        checkInvariants(table);
    }

    private static void testExactThreshold32() throws Exception {
        HashTable<String> table = new HashTable<>();
        putRange(table, 0, 23);
        check(table.size() == 24, "size at 32-bucket threshold");
        check(capacityOf(table) == 32, "capacity should still be 32 at load 0.75");
        table.put(24, "v24");
        check(table.size() == 25, "size after crossing 32-bucket threshold");
        check(capacityOf(table) == 64, "capacity should be 64 after 25th insert");
        verifyRange(table, 0, 24);
        checkInvariants(table);
    }

    private static void testExactThreshold64() throws Exception {
        HashTable<String> table = new HashTable<>();
        putRange(table, 0, 47);
        check(table.size() == 48, "size at 64-bucket threshold");
        check(capacityOf(table) == 64, "capacity should still be 64 at load 0.75");
        table.put(48, "v48");
        check(table.size() == 49, "size after crossing 64-bucket threshold");
        check(capacityOf(table) == 128, "capacity should be 128 after 49th insert");
        verifyRange(table, 0, 48);
        checkInvariants(table);
    }

    private static void testExactThreshold128() throws Exception {
        HashTable<String> table = new HashTable<>();
        putRange(table, 0, 95);
        check(table.size() == 96, "size at 128-bucket threshold");
        check(capacityOf(table) == 128, "capacity should still be 128 at load 0.75");
        table.put(96, "v96");
        check(table.size() == 97, "size after crossing 128-bucket threshold");
        check(capacityOf(table) == 256, "capacity should be 256 after 97th insert");
        verifyRange(table, 0, 96);
        checkInvariants(table);
    }

    private static void testResizePreservesAllValues() throws Exception {
        HashTable<String> table = new HashTable<>();
        for (int key = 0; key < 100; key++) {
            table.put(key, "val-" + key);
        }
        check(table.size() == 100, "size after 100 inserts");
        check(capacityOf(table) == 256, "capacity should be 256 after 100 inserts");
        for (int key = 0; key < 100; key++) {
            check(table.containsKey(key), "missing key after resize " + key);
            checkEquals("val-" + key, table.get(key), "value after resize at key " + key);
        }
        check(!table.containsKey(100), "absent key 100 should stay absent");
        check(!table.containsKey(-1), "absent key -1 should stay absent");
        checkSame(null, table.get(100), "get absent key after resize");
        checkInvariants(table);
    }

    private static void testMultiResizeReachability() throws Exception {
        HashTable<String> table = new HashTable<>();
        for (int i = 0; i < 1000; i++) {
            int key = (i * 37) % 1000;
            table.put(key, "x" + key);
        }
        check(table.size() == 1000, "size after 1000 scrambled inserts");
        check(capacityOf(table) == 2048, "capacity should be 2048 after 1000 inserts");
        for (int key = 0; key < 1000; key++) {
            check(table.containsKey(key), "missing key after multi-resize " + key);
            checkEquals("x" + key, table.get(key), "value after multi-resize at key " + key);
        }
        checkInvariants(table);
    }

    private static void testResizeRehashesNegativeKeys() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(Integer.MIN_VALUE, "min");
        table.put(-1, "m1");
        table.put(-2, "m2");
        table.put(-16, "m16");
        table.put(-17, "m17");
        table.put(-100, "m100");
        for (int key = 1; key <= 20; key++) {
            table.put(key, "p" + key);
        }
        check(table.size() == 26, "size after negative and positive keys");
        check(capacityOf(table) == 64, "26 keys should resize capacity to 64");

        check(bucketIndexContaining(table, Integer.MIN_VALUE) == 0, "MIN_VALUE bucket at 64");
        check(bucketIndexContaining(table, -1) == 63, "-1 bucket at 64");
        check(bucketIndexContaining(table, -2) == 62, "-2 bucket at 64");
        check(bucketIndexContaining(table, -16) == 48, "-16 bucket at 64");
        check(bucketIndexContaining(table, -17) == 47, "-17 bucket at 64");
        check(bucketIndexContaining(table, -100) == 28, "-100 bucket at 64");

        checkEquals("min", table.get(Integer.MIN_VALUE), "MIN_VALUE after rehash");
        checkEquals("m1", table.get(-1), "-1 after rehash");
        checkEquals("m2", table.get(-2), "-2 after rehash");
        checkEquals("m16", table.get(-16), "-16 after rehash");
        checkEquals("m17", table.get(-17), "-17 after rehash");
        checkEquals("m100", table.get(-100), "-100 after rehash");
        for (int key = 1; key <= 20; key++) {
            checkEquals("p" + key, table.get(key), "positive key after rehash " + key);
        }
        checkInvariants(table);
    }

    private static void testChainIntegrityAfterResize() throws Exception {
        HashTable<String> table = new HashTable<>();
        for (int i = 0; i < 20; i++) {
            int key = i * 16;
            table.put(key, "v" + key);
        }
        check(table.size() == 20, "size after multiples of 16");
        check(capacityOf(table) == 32, "20 keys should resize capacity to 32");

        List<Integer> bucket0 = chainKeys(table, 0);
        List<Integer> bucket16 = chainKeys(table, 16);
        check(bucket0.size() == 10, "bucket 0 should hold even multiples of 16");
        check(bucket16.size() == 10, "bucket 16 should hold odd multiples of 16");
        Collections.sort(bucket0);
        Collections.sort(bucket16);
        for (int i = 0; i < 10; i++) {
            check(bucket0.get(i).intValue() == i * 32, "bucket 0 key at position " + i);
            check(bucket16.get(i).intValue() == i * 32 + 16, "bucket 16 key at position " + i);
        }
        for (int i = 0; i < 20; i++) {
            int key = i * 16;
            checkEquals("v" + key, table.get(key), "value after chain split " + key);
        }
        checkInvariants(table);
    }

    private static void testRemoveAllAndReinsert() throws Exception {
        HashTable<Integer> table = new HashTable<>();
        for (int key = 0; key < 100; key++) {
            table.put(key, key * 3);
        }
        int capacityBefore = capacityOf(table);
        check(capacityBefore == 256, "capacity before removals should be 256");

        List<Integer> keys = new ArrayList<>();
        for (int key = 0; key < 100; key++) {
            keys.add(key);
        }
        Collections.shuffle(keys, new Random(99));

        int remaining = 100;
        for (int key : keys) {
            checkEquals(key * 3, table.remove(key), "remove value at key " + key);
            remaining--;
            check(table.size() == remaining, "size after removing key " + key);
            check(!table.containsKey(key), "removed key " + key + " should be absent");
            checkInvariants(table);
        }
        check(table.isEmpty(), "table should be empty after removing all keys");
        check(capacityOf(table) == capacityBefore, "removals must not shrink capacity");

        for (int key = 0; key < 100; key++) {
            table.put(key, key * 3);
        }
        check(table.size() == 100, "size after reinserting all keys");
        check(capacityOf(table) == capacityBefore, "reinsertion should reuse capacity");
        for (int key = 0; key < 100; key++) {
            checkEquals(key * 3, table.get(key), "reinserted value at key " + key);
        }
        checkInvariants(table);
    }

    private static void testSizeAndIsEmpty() throws Exception {
        HashTable<Integer> table = new HashTable<>();
        check(table.size() == 0, "initial size");
        check(table.isEmpty(), "initial empty state");

        table.put(1, 10);
        check(table.size() == 1, "size after first put");
        check(!table.isEmpty(), "not empty after first put");

        table.put(1, 20);
        check(table.size() == 1, "replacement should not change size");

        table.put(2, null);
        check(table.size() == 2, "null value should count as an entry");
        check(!table.isEmpty(), "null value entry should keep table non-empty");

        checkSame(null, table.remove(3), "remove absent key");
        check(table.size() == 2, "absent remove should not change size");

        checkEquals(20, table.remove(1), "remove key 1 value");
        check(table.size() == 1, "size after removing key 1");

        checkSame(null, table.remove(2), "remove key 2 with null value");
        check(table.size() == 0, "size after removing key 2");
        check(table.isEmpty(), "empty after removing all keys");
        checkInvariants(table);
    }

    private static void testDuplicateKeyAcrossResizes() throws Exception {
        HashTable<Integer> table = new HashTable<>();
        table.put(7, 0);
        for (int key = 0; key <= 100; key++) {
            if (key != 7) {
                table.put(key, key * 10);
            }
        }
        check(table.size() == 101, "duplicate key should be counted once");
        check(capacityOf(table) == 256, "101 unique keys should resize to 256");
        checkEquals(0, table.get(7), "value of duplicate key before replacement");

        table.put(7, 999);
        check(table.size() == 101, "replacement across resizes should not change size");
        check(capacityOf(table) == 256, "replacement should not resize");
        checkEquals(999, table.get(7), "value after replacement");

        for (int value = 0; value < 50; value++) {
            table.put(7, value);
        }
        check(table.size() == 101, "repeated replacement should not change size");
        checkEquals(49, table.get(7), "last replacement value");
        for (int key = 0; key <= 100; key++) {
            if (key != 7) {
                checkEquals(key * 10, table.get(key), "value at key " + key);
            }
        }
        checkInvariants(table);
    }

    private static void testZeroVsMinValueKeys() throws Exception {
        HashTable<String> table = new HashTable<>();
        table.put(0, "zero");
        table.put(Integer.MIN_VALUE, "min");
        check(table.size() == 2, "zero and MIN_VALUE are distinct keys");
        check(bucketIndexContaining(table, 0) == 0, "key 0 should be in bucket 0");
        check(bucketIndexContaining(table, Integer.MIN_VALUE) == 0,
                "MIN_VALUE should also be in bucket 0");
        check(chainKeys(table, 0).size() == 2, "bucket 0 should hold both distinct keys");
        checkEquals("zero", table.get(0), "value for key 0");
        checkEquals("min", table.get(Integer.MIN_VALUE), "value for MIN_VALUE");

        checkEquals("zero", table.remove(0), "remove key 0");
        check(table.containsKey(Integer.MIN_VALUE), "MIN_VALUE should remain after removing 0");
        checkSame(null, table.get(0), "key 0 should be absent after removal");
        checkEquals("min", table.remove(Integer.MIN_VALUE), "remove MIN_VALUE");
        check(table.isEmpty(), "table should be empty after removing both keys");
        checkInvariants(table);
    }

    private static void testFuzzSmallRange() throws Exception {
        HashTable<Integer> table = new HashTable<>();
        HashMap<Integer, Integer> model = new HashMap<>();
        Random rnd = new Random(2024);

        for (int step = 0; step < 3000; step++) {
            int key = rnd.nextInt(101) - 50;
            int op = rnd.nextInt(100);
            if (op < 45) {
                int value = step + 1;
                table.put(key, value);
                model.put(key, value);
            } else if (op < 65) {
                checkEquals(model.get(key), table.get(key), "fuzz get at step " + step);
            } else if (op < 85) {
                checkEquals(model.remove(key), table.remove(key),
                        "fuzz remove at step " + step);
            } else {
                check(model.containsKey(key) == table.containsKey(key),
                        "fuzz containsKey at step " + step);
            }

            check(table.size() == model.size(), "fuzz size at step " + step);
            check(model.containsKey(key) == table.containsKey(key),
                    "fuzz containsKey after op at step " + step);
            checkEquals(model.get(key), table.get(key),
                    "fuzz get after op at step " + step);
            checkInvariants(table);
        }

        for (int key = -60; key <= 60; key++) {
            check(model.containsKey(key) == table.containsKey(key),
                    "final containsKey at key " + key);
            checkEquals(model.get(key), table.get(key), "final get at key " + key);
        }
        checkInvariants(table);
    }

    private static void testFuzzWideKeysGrowth() throws Exception {
        HashTable<Integer> table = new HashTable<>();
        HashMap<Integer, Integer> model = new HashMap<>();
        Random rnd = new Random(777);

        for (int step = 0; step < 4000; step++) {
            int key = rnd.nextInt();
            int op = rnd.nextInt(100);
            if (op < 60) {
                int value = step + 1;
                table.put(key, value);
                model.put(key, value);
            } else if (op < 70) {
                checkEquals(model.remove(key), table.remove(key),
                        "wide fuzz remove at step " + step);
            } else if (op < 85) {
                checkEquals(model.get(key), table.get(key), "wide fuzz get at step " + step);
            } else {
                check(model.containsKey(key) == table.containsKey(key),
                        "wide fuzz containsKey at step " + step);
            }

            check(table.size() == model.size(), "wide fuzz size at step " + step);
            check(model.containsKey(key) == table.containsKey(key),
                    "wide fuzz containsKey after op at step " + step);
            checkEquals(model.get(key), table.get(key),
                    "wide fuzz get after op at step " + step);
            if (step % 11 == 0) {
                checkInvariants(table);
            }
        }

        for (Integer key : model.keySet()) {
            check(table.containsKey(key), "wide final containsKey at key " + key);
            checkEquals(model.get(key), table.get(key), "wide final get at key " + key);
        }
        check(table.size() == model.size(), "wide final size");
        checkInvariants(table);
    }

    private static void testFuzzClusteredKeys() throws Exception {
        HashTable<Integer> table = new HashTable<>();
        HashMap<Integer, Integer> model = new HashMap<>();
        Random rnd = new Random(4242);

        for (int step = 0; step < 4000; step++) {
            int key = 16 * rnd.nextInt(400) + rnd.nextInt(4);
            int op = rnd.nextInt(100);
            if (op < 55) {
                int value = step + 1;
                table.put(key, value);
                model.put(key, value);
            } else if (op < 70) {
                checkEquals(model.remove(key), table.remove(key),
                        "clustered fuzz remove at step " + step);
            } else if (op < 85) {
                checkEquals(model.get(key), table.get(key),
                        "clustered fuzz get at step " + step);
            } else {
                check(model.containsKey(key) == table.containsKey(key),
                        "clustered fuzz containsKey at step " + step);
            }

            check(table.size() == model.size(), "clustered fuzz size at step " + step);
            check(model.containsKey(key) == table.containsKey(key),
                    "clustered fuzz containsKey after op at step " + step);
            checkEquals(model.get(key), table.get(key),
                    "clustered fuzz get after op at step " + step);
            if (step % 5 == 0) {
                checkInvariants(table);
            }
        }

        for (Integer key : model.keySet()) {
            check(table.containsKey(key), "clustered final containsKey at key " + key);
            checkEquals(model.get(key), table.get(key), "clustered final get at key " + key);
        }
        check(table.size() == model.size(), "clustered final size");
        checkInvariants(table);
    }

    private static void testInvariantAfterEveryOperation() throws Exception {
        HashTable<String> table = new HashTable<>();
        for (int key = 0; key <= 40; key++) {
            table.put(key, "k" + key);
            checkInvariants(table);
        }
        for (int key = 0; key <= 40; key++) {
            table.put(key, "r" + key);
            checkInvariants(table);
        }
        table.put(5, null);
        checkInvariants(table);
        check(!table.containsKey(1000), "absent key should stay absent");
        checkInvariants(table);

        for (int key = 0; key <= 40; key += 2) {
            check(!table.isEmpty(), "table should not be empty before removal");
            table.remove(key);
            checkInvariants(table);
        }
        for (int key = 0; key <= 40; key += 2) {
            check(!table.containsKey(key), "even key should be removed: " + key);
        }
        for (int key = 1; key <= 40; key += 2) {
            check(table.containsKey(key), "odd key should remain: " + key);
        }

        for (int key = 1; key <= 40; key += 2) {
            table.remove(key);
            checkInvariants(table);
        }
        check(table.isEmpty(), "table should be empty after removing all keys");
        checkInvariants(table);

        for (int key = 0; key <= 20; key++) {
            table.put(key, "again" + key);
            checkInvariants(table);
        }
        for (int key = 0; key <= 20; key++) {
            checkEquals("again" + key, table.get(key), "reinserted value at key " + key);
        }
        checkInvariants(table);
    }
}
