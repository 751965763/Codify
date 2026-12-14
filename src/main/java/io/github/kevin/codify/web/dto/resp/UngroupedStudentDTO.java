package io.github.kevin.codify.web.dto.resp;

import lombok.Getter;
import lombok.Setter;

/** 课程内尚未分组的选课学生。 */
@Getter
@Setter
public class UngroupedStudentDTO {

    private Long userId;

    private String username;

    private String nickname;

    private Long classId;

    private String className;
}
