package io.github.kevin.shellforge.web.dto;

import jakarta.validation.constraints.AssertTrue;
import lombok.Getter;
import lombok.Setter;

/**
 * 创建菜单/模块请求体（V8 新增）。
 *
 * <p>节点类型由 {@code parentId} 判定：
 * <ul>
 *   <li>{@code parentId=null} → 模块节点：moduleName + moduleIcon 必填，menuName + menuPath 应为空</li>
 *   <li>{@code parentId≠null} → 菜单节点：menuName + menuPath 必填，moduleName + moduleIcon 应为空</li>
 * </ul>
 */
@Getter
@Setter
public class SysMenuCreateRequest {

    /** 模块名称（仅模块节点） */
    private String moduleName;

    /** 模块图标组件名（仅模块节点） */
    private String moduleIcon;

    /** 菜单名称（仅菜单节点） */
    private String menuName;

    /** 菜单路由路径（仅菜单节点） */
    private String menuPath;

    /** 前端组件路径（仅菜单节点，如 'system/user/index'；模块节点自动设为 'BasicLayout'） */
    private String component;

    /** 父节点ID：0=根模块，非0=挂载到模块下作为菜单 */
    private Long parentId;

    /** 排序号（默认 0） */
    private Integer sort;

    /** 状态：1=启用，0=禁用（默认 1） */
    private Integer status;

    /**
     * 跨字段校验：模块节点必须填写 moduleName，菜单节点必须填写 menuName + menuPath。
     *
     * <p>节点类型判定：parentId 为 null 或 0 → 模块节点；parentId > 0 → 菜单节点。
     * 前端新增模块时固定传 parentId=0，因此必须将 0 也视为模块节点。
     */
    @AssertTrue(message = "模块节点必须填写 moduleName，菜单节点必须填写 menuName + menuPath")
    public boolean isNodeTypeValid() {
        if (parentId == null || parentId == 0) {
            // 模块节点
            return moduleName != null && !moduleName.isBlank();
        } else {
            // 菜单节点
            return menuName != null && !menuName.isBlank()
                    && menuPath != null && !menuPath.isBlank();
        }
    }
}
