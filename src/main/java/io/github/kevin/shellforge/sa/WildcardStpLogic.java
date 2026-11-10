package io.github.kevin.shellforge.sa;

import cn.dev33.satoken.stp.StpLogic;
import java.util.List;

/**
 * 自定义 StpLogic：支持通配符 "*" 权限码。
 *
 * <p>当用户的权限列表中包含 "*" 时，{@link #hasPermission(String)} 和
 * {@link #checkPermission(String)} 永远返回 true / 直接放行，
 * 实现 super-admin 全权限放行。这对 {@code @SaCheckPermission} 注解同样生效，
 * 即使具体的权限码（如 {@code user:list}）未在 permission 表中登记也能通过校验。
 *
 * <p>注册方式：在 {@link io.github.kevin.shellforge.config.SaTokenConfig} 中通过
 * {@code @Bean} + {@code StpUtil.setStpLogic()} 替换默认实现。
 */
public class WildcardStpLogic extends StpLogic {

    /** 默认登录类型，与 Sa-Token 默认值一致。 */
    private static final String DEFAULT_LOGIN_TYPE = "login";

    public WildcardStpLogic() {
        super(DEFAULT_LOGIN_TYPE);
    }

    /**
     * 判断当前账号是否拥有指定权限（含通配符 "*" 放行逻辑）。
     *
     * @param permission 待校验的权限码
     * @return 是否拥有该权限
     */
    @Override
    public boolean hasPermission(String permission) {
        List<String> permissionList = getPermissionList();
        if (permissionList != null && permissionList.contains("*")) {
            return true;
        }
        return super.hasPermission(permission);
    }

    /**
     * 判断指定账号是否拥有指定权限（含通配符 "*" 放行逻辑）。
     *
     * @param loginId    账号ID
     * @param permission 待校验的权限码
     * @return 是否拥有该权限
     */
    @Override
    public boolean hasPermission(Object loginId, String permission) {
        List<String> permissionList = getPermissionList(loginId);
        if (permissionList != null && permissionList.contains("*")) {
            return true;
        }
        return super.hasPermission(loginId, permission);
    }

    /**
     * 校验当前账号是否拥有指定权限，不通过则抛异常（含通配符 "*" 放行逻辑）。
     *
     * <p>覆盖此方法确保 {@code @SaCheckPermission} AOP 注解处理时也能识别通配符。
     *
     * @param permission 待校验的权限码
     */
    @Override
    public void checkPermission(String permission) {
        if (permission == null || permission.isEmpty()) {
            return;
        }
        List<String> permissionList = getPermissionList();
        if (permissionList != null && permissionList.contains("*")) {
            return;
        }
        super.checkPermission(permission);
    }
}
