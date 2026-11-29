package io.github.kevin.codify.service.internal;

import io.github.kevin.codify.entity.User;

/**
 * 用户账号实体读写内部边界。
 *
 * <p>仅供服务内部编排使用；Controller 与跨模块公共调用必须使用 {@code UserService} 的 DTO 契约。
 */
public interface UserAccountService {

    /** 按用户名查询账号，不存在返回 null。 */
    User getByUsername(String username);

    /** 按 ID 查询账号，不存在返回 null。 */
    User getById(Long id);

    /** 按实体 ID 新增或更新账号，并维护审计时间。 */
    void saveOrUpdate(User user);
}
