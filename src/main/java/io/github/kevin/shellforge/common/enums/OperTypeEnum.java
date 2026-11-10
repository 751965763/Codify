package io.github.kevin.shellforge.common.enums;

import lombok.Getter;

/**
 * 操作类型枚举，与 {@code sys_operation_log.oper_type} 字段对应。
 *
 * <p>每个枚举值携带中文标签，前端可直接用于标签渲染。
 */
@Getter
public enum OperTypeEnum {

    QUERY("查询"),
    ADD("新增"),
    UPDATE("修改"),
    DELETE("删除"),
    LOGIN("登录"),
    EXPORT("导出"),
    ONLINE("上线"),
    OFFLINE("下线"),
    OTHER("其他");

    private final String label;

    OperTypeEnum(String label) {
        this.label = label;
    }
}
