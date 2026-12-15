package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 课程视图对象（列表/详情）。 */
@Getter
@Setter
public class CourseDTO {

    private Long id;

    private String code;

    private String name;

    private String description;

    /** 课程封面图片地址；为空时前端按课程名/ID 回退预设封面。 */
    private String cover;

    private String term;

    private String templateType;

    /** IDE 模式：MONACO=内置编辑器 / CODE_SERVER=容器化 VS Code。 */
    private String ideMode;

    private Integer status;

    /** 选课人数（列表聚合）。 */
    private Long studentCount;

    /** 班级数（列表聚合）。 */
    private Long classCount;

    private LocalDateTime createdAt;

    /** 当前用户是否任课该课程。 */
    private Boolean teaching;

    /** 当前用户是否选修该课程。 */
    private Boolean learning;
}
