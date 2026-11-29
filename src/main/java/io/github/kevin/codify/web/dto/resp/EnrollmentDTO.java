package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 选课关系视图对象。 */
@Getter
@Setter
public class EnrollmentDTO {

    private Long id;

    private Long userId;

    private String username;

    private String nickname;

    private Long classId;

    private String className;

    private LocalDateTime enrolledAt;
}
