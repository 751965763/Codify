package io.github.kevin.codify.web.dto.req;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 分配角色请求体：{@code {roleIds:[]}}。
 */
@Getter
@Setter
public class AssignRoleRequest {

    /** 待分配的角色 id 列表（空列表表示清空全部角色） */
    private List<Long> roleIds = List.of();
}
