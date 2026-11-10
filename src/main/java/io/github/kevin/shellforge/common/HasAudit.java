package io.github.kevin.shellforge.common;

import java.time.LocalDateTime;

/**
 * 审计字段标记接口。所有需要自动填充 createdAt/updatedAt 的实体必须实现此接口，
 * 由 {@code AuditMetaObjectHandler} 与 {@code AbstractCrudService} 的兜底逻辑统一处理。
 */
public interface HasAudit {
    void setCreatedAt(LocalDateTime time);
    void setUpdatedAt(LocalDateTime time);
    LocalDateTime getCreatedAt();
    LocalDateTime getUpdatedAt();
}
