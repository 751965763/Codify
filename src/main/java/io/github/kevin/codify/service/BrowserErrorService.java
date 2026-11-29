package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.req.BrowserErrorReportRequest;

/** Browser diagnostics ingestion boundary. */
public interface BrowserErrorService {
    int report(BrowserErrorReportRequest request);
}
