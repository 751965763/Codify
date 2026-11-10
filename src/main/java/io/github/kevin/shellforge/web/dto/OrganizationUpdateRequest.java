package io.github.kevin.shellforge.web.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 更新组织请求体（部分更新，所有字段均可为空）。
 */
@Getter
@Setter
public class OrganizationUpdateRequest {

    private String name;

    private String code;

    private String description;

    private Integer status;
}
