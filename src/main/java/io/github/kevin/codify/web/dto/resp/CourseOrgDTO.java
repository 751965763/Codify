package io.github.kevin.codify.web.dto.resp;

import lombok.Getter;
import lombok.Setter;

/** 课程关联组织视图（含组织成员数，供课程管理页展示）。 */
@Getter
@Setter
public class CourseOrgDTO {

    private Long orgId;

    private String orgName;

    private String orgCode;

    /** 组织内启用用户数（即潜在学生数）。 */
    private Long memberCount;
}
