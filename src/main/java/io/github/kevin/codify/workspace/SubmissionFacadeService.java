package io.github.kevin.codify.workspace;

import io.github.kevin.codify.web.dto.resp.SubmissionArchiveDTO;
import io.github.kevin.codify.web.dto.resp.SubmissionPreviewDTO;

/** Authorized DTO boundary for submission detail and frozen artifacts. */
public interface SubmissionFacadeService {
    SubmissionService.SubmissionRow detail(Long id);

    SubmissionPreviewDTO preview(Long id);

    SubmissionArchiveDTO archive(Long id) throws java.io.IOException;

    SubmissionArchiveDTO exportAssignment(Long assignmentId) throws java.io.IOException;
}
