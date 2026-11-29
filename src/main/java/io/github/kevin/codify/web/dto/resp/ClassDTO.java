package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 班级视图对象。 */
@Getter
@Setter
public class ClassDTO {

    private Long id;

    private Long courseId;

    private String name;

    private String term;

    /** 班级选课人数。 */
    private Long studentCount;

    private LocalDateTime createdAt;
}
