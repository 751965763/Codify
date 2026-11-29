package io.github.kevin.codify.web.dto.req;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 分配权限请求体：{@code {permissionIds:[]}}。
 */
@Getter
@Setter
public class AssignPermissionRequest {

    /** 待分配的权限 id 列表（空列表表示清空全部权限） */
    private List<Long> permissionIds = List.of();
}
