package io.github.kevin.codify.service;

import java.util.Map;

/** Aggregates protected platform metrics. */
public interface AdminMetricsService {
    Map<String, Object> metrics();

    void incrementPreviewRequest();

    void incrementPreviewError();
}
