package io.github.kevin.shellforge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.web.dto.AssignPermissionRequest;
import io.github.kevin.shellforge.web.dto.RoleCreateRequest;
import io.github.kevin.shellforge.web.dto.RoleDTO;
import io.github.kevin.shellforge.web.dto.RoleUpdateRequest;
import java.util.List;

/**
 * 角色业务服务接口（RBAC）。
 */
public interface RoleService {

    /** 分页查询角色（按名称/编码关键字搜索）。 */
    IPage<RoleDTO> page(String keyword, long current, long size);

    /** 全部角色列表（分配用户弹窗回显用）。 */
    List<RoleDTO> list();

    /** 创建角色（编码唯一）。 */
    RoleDTO create(RoleCreateRequest request);

    /** 更新角色。 */
    RoleDTO update(Long id, RoleUpdateRequest request);

    /** 删除角色（级联清理角色-权限关联）。 */
    void delete(Long id);

    /** 分配权限（先删后插）。 */
    void assignPermissions(Long roleId, List<Long> permissionIds);
}
