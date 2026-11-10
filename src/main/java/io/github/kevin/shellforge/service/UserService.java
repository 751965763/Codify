package io.github.kevin.shellforge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.entity.User;
import io.github.kevin.shellforge.web.dto.UserCreateRequest;
import io.github.kevin.shellforge.web.dto.UserDTO;
import io.github.kevin.shellforge.web.dto.UserUpdateRequest;
import java.util.List;

/**
 * 用户业务服务接口（RBAC 用户管理增强）。
 */
public interface UserService {

    /** 按用户名查询用户（不存在返回 null）。 */
    User getByUsername(String username);

    /** 按 id 查询用户（不存在返回 null）。 */
    User getById(Long id);

    /** 更新最后登录时间。 */
    void updateLastLogin(Long userId);

    /** 新增或更新用户（自动维护 createdAt / updatedAt）。 */
    void saveOrUpdate(User user);

    /** 分页查询用户（按用户名/昵称关键字模糊搜索；orgId 非空时按所属组织精确过滤）。 */
    IPage<UserDTO> getUserPage(String keyword, Long orgId, long current, long size);

    /** 全部用户列表（分配角色弹窗回显用）。 */
    List<UserDTO> list();

    /** 创建用户（密码 BCrypt 加密存储）。 */
    UserDTO create(UserCreateRequest request);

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
}
