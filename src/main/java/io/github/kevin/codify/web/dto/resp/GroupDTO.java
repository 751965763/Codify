package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 学生小组视图对象。 */
@Getter
@Setter
public class GroupDTO {

    private Long id;

    private Long courseId;

    private Long classId;

    private String className;

    private String name;

    private String description;

    private Long leaderUserId;

    private String leaderName;

    /** 组内成员数。 */
    private Long memberCount;

    private Integer status;

    private LocalDateTime createdAt;
}
