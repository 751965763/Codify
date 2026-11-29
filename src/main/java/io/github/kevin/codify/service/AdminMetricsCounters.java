package io.github.kevin.codify.service;

import java.util.concurrent.atomic.AtomicLong;

/** Process-local counters shared by preview instrumentation and metric aggregation. */
public final class AdminMetricsCounters {
    private static final AtomicLong REQUESTS = new AtomicLong();
    private static final AtomicLong ERRORS = new AtomicLong();

    private AdminMetricsCounters() {
    }

    public static void incrementPreviewRequest() {
        REQUESTS.incrementAndGet();
    }

    public static void incrementPreviewError() {
        ERRORS.incrementAndGet();
    }

    public static long previewRequests() {
        return REQUESTS.get();
    }

    public static long previewErrors() {
        return ERRORS.get();
    }
}
