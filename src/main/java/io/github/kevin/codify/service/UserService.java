package io.github.kevin.codify.service;

import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.web.dto.req.UserCreateRequest;
import io.github.kevin.codify.web.dto.resp.UserCredentialsDTO;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import io.github.kevin.codify.web.dto.resp.UserImportResult;
import io.github.kevin.codify.web.dto.req.UserImportRow;
import io.github.kevin.codify.web.dto.req.UserUpdateRequest;
import java.util.Collection;
import java.util.List;

/**
 * 用户业务服务接口（RBAC 用户管理增强）。
 *
 * <p>公共契约只暴露 DTO、PageResult 与 ID；账号实体读写仅限
 * {@code service.internal.UserAccountService}。
 */
public interface UserService {

    /** Controller-facing user projection（不存在返回 null）。 */
    UserDTO getUserDTOById(Long id);

    /** Controller-facing authentication projection（不存在返回 null）。 */
    UserCredentialsDTO getCredentialsByUsername(String username);

    /** 更新最后登录时间。 */
    void updateLastLogin(Long userId);

    /** 分页查询用户（按用户名/昵称关键字模糊搜索；orgId 非空时按所属组织精确过滤）。 */
    PageResult<UserDTO> getUserPage(String keyword, Long orgId, long current, long size);

    /** 全部用户列表（分配角色弹窗回显用）。 */
    List<UserDTO> list();

    /** 批量读取基础用户投影，不加载角色与组织聚合。 */
    List<UserDTO> listByIds(Collection<Long> ids);

    /** 按组织读取用户 ID；orgId 为空表示未分组用户。 */
    List<Long> listIdsByOrganization(Long orgId);

    /** 用户总数（管理看板聚合）。 */
    long count();

    /** 创建用户（密码 BCrypt 加密存储）。 */
    UserDTO create(UserCreateRequest request);

    /**
     * 批量导入用户（用户名 / 昵称 / 所属组织名称）。
     *
     * <p>逐行创建：用户名已存在、组织名称不存在或行为空时跳过该行并记录原因，
     * 不影响其他行；成功用户使用统一初始密码。
     */
    UserImportResult importUsers(List<UserImportRow> rows);

    /** 更新用户（password 非空时重新加密）。 */
    UserDTO update(Long id, UserUpdateRequest request);

    /** 删除用户（级联清理用户-角色关联）。 */
    void delete(Long id);

    /** 分配角色（先删后插）。 */
    void assignRoles(Long userId, List<Long> roleIds);

    /**
     * 修改当前登录用户密码（个人中心）。
     *
     * <p>校验旧密码正确、新密码不得与旧密码相同后，以 BCrypt 加密写入。
     * 仅需登录态，不依赖任何权限码。
     */
    void changePassword(Long userId, String oldPassword, String newPassword);

    /**
     * 管理员重置密码（FR-01-01 运营配套）：BCrypt 重写密码并撤销该用户全部刷新令牌。
     *
     * @return 重置后的临时密码（返回给管理员转告学生）
     */
    String resetPasswordByAdmin(Long userId, String newPassword);
}
