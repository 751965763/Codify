package io.github.kevin.codify.web.dto.resp;

import io.github.kevin.codify.web.dto.resp.EduAssignmentDTO;

/** Assignment list item with the current user's submission count. */
public record AssignmentDTO(EduAssignmentDTO assignment, Long attemptCount) {
}
