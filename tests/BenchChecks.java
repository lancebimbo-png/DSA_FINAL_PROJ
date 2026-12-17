// BenchChecks.java: correctness cross-checks for the three benchmark comparisons.
// No java.util collections are used.
public class BenchChecks {

    static final class CheckResult {
        final boolean ok;
        final String detail;

        CheckResult(boolean ok, String detail) {
            this.ok = ok;
            this.detail = detail;
        }
    }

    // Exact dist-array equality, plus a checksum of all reachable distances.
    static CheckResult distances(long[] actual, long[] baseline) {
        if (actual.length != baseline.length) {
            return new CheckResult(false,
                    "length " + actual.length + " vs " + baseline.length);
        }
        long checksum = 0L;
        for (int i = 0; i < actual.length; i++) {
            if (actual[i] != baseline[i]) {
                return new CheckResult(false,
                        "dist mismatch at " + i + ": " + actual[i] + " vs " + baseline[i]);
            }
            if (actual[i] != BenchBaselines.INF) {
                checksum += actual[i];
            }
        }
        return new CheckResult(true, "checksum=" + checksum);
    }

    // Full extraction-order equality for (id, severity, arrival).
    static CheckResult queueOrder(int[] actualId, int[] actualSeverity, int[] actualArrival,
            int[] baselineId, int[] baselineSeverity, int[] baselineArrival) {
        int n = actualId.length;
        if (baselineId.length != n || baselineSeverity.length != n || baselineArrival.length != n
                || actualSeverity.length != n || actualArrival.length != n) {
            return new CheckResult(false, "queue sequence length mismatch");
        }
        long checksum = 0L;
        for (int i = 0; i < n; i++) {
            if (actualId[i] != baselineId[i]
                    || actualSeverity[i] != baselineSeverity[i]
                    || actualArrival[i] != baselineArrival[i]) {
                return new CheckResult(false, "order mismatch at position " + i);
            }
            checksum += actualId[i];
            checksum += actualSeverity[i];
            checksum += actualArrival[i];
        }
        return new CheckResult(true, "checksum=" + checksum + ",count=" + n);
    }

    // Exact lookup-result equality, plus a checksum of the values returned.
    static CheckResult lookups(int[] actual, int[] baseline) {
        if (actual.length != baseline.length) {
            return new CheckResult(false,
                    "length " + actual.length + " vs " + baseline.length);
        }
        long checksum = 0L;
        for (int i = 0; i < actual.length; i++) {
            if (actual[i] != baseline[i]) {
                return new CheckResult(false,
                        "lookup mismatch at " + i + ": " + actual[i] + " vs " + baseline[i]);
            }
            checksum += actual[i];
        }
        return new CheckResult(true, "checksum=" + checksum);
    }
}
