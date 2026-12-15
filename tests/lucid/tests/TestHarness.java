package lucid.tests;

import java.util.ArrayList;
import java.util.List;

/**
 * A tiny test harness in plain Java (no JUnit, no dependencies).
 * Each test is a named Runnable-like body; a failed check throws, the
 * harness records it, and the process exit code reports the outcome.
 */
public final class TestHarness {

    /** A test body that may throw anything. */
    public interface Body {
        void run() throws Exception;
    }

    private int passed;
    private final List<String> failures = new ArrayList<>();

    public void test(String name, Body body) {
        try {
            body.run();
            passed++;
            System.out.println("  PASS  " + name);
        } catch (Throwable t) {
            failures.add(name + " - " + t);
            System.out.println("  FAIL  " + name + "\n        " + t);
            StackTraceElement[] st = t.getStackTrace();
            for (int i = 0; i < Math.min(4, st.length); i++) {
                System.out.println("          at " + st[i]);
            }
        }
    }

    public void section(String title) {
        System.out.println("\n" + title);
    }

    /** Prints the summary and returns the process exit code. */
    public int finish() {
        System.out.println("\n" + passed + " passed, " + failures.size() + " failed");
        for (String f : failures) {
            System.out.println("  failed: " + f);
        }
        return failures.isEmpty() ? 0 : 1;
    }

    public static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void equal(long expected, long actual, String what) {
        if (expected != actual) {
            throw new AssertionError(what + ": expected " + expected + " but was " + actual);
        }
    }

    public static void equal(Object expected, Object actual, String what) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(what + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }

    public static void near(double expected, double actual, double tolerance, String what) {
        if (Double.isNaN(actual) || Math.abs(expected - actual) > tolerance) {
            throw new AssertionError(what + ": expected " + expected + " but was " + actual);
        }
    }
}
