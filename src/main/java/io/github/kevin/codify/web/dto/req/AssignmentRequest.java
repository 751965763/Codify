package io.github.kevin.codify.web.dto.req;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Shared create/update request for assignments. */
@Getter
@Setter
public class AssignmentRequest {
    private String cdnAllowlist;
    private String description;
    private LocalDateTime deadline;
    private Integer allowLate;
    private Long courseId;
    private Integer engineeringMode;
    private Integer maxAttempts;
    private Integer status;
    private String templatePath;
    private String title;
}
