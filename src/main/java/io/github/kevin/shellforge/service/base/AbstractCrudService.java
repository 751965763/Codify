package io.github.kevin.shellforge.service.base;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.common.HasAudit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 通用 CRUD 服务基类（模板方法模式）。
 *
 * <p>子类通过泛型 {@code <E, D, C, U>} 声明实体 / DTO / 创建请求 / 更新请求，
 * 并实现 {@code toDTO / toCreateEntity / applyUpdate / resourceName} 四个抽象方法；
 * 差异业务（唯一性校验、关联清理、加密、批量回填等）通过钩子方法或自定义方法扩展。
 *
 * @param <E> 实体
 * @param <D> DTO
 * @param <C> 创建请求
 * @param <U> 更新请求
 */
public abstract class AbstractCrudService<E, D, C, U>  {

    /**
     * Spring 依据子类泛型 E 自动匹配对应的 BaseMapper 实现（如 Role → RoleMapper）。
     */
    @Autowired
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    protected BaseMapper<E> baseMapper;

    // ==================== 子类必须实现 ====================

    /** 实体 → DTO */
    protected abstract D toDTO(E entity);

    /** 创建请求 → 实体 */
    protected abstract E toCreateEntity(C request);

    /** 更新请求合并到实体（处理部分更新） */
    protected abstract void applyUpdate(U request, E entity);

    /** 资源中文名（用于异常信息） */
    protected abstract String resourceName();

    // ==================== 钩子方法（可选重写） ====================

    /** 创建前校验 */
    protected void beforeCreate(C request) {}

    /** 更新前校验 */
    protected void beforeUpdate(U request, E entity) {}

    /** 删除前清理（如删关联表） */
    protected void beforeDelete(E entity) {}

    /** 创建后处理（如发事件、写日志） */
    protected void afterCreate(E entity) {}

    /** 删除后处理 */
    protected void afterDelete(E entity) {}

    // ==================== 通用 CRUD ====================

    @Transactional
    public D create(C request) {
        beforeCreate(request);
        E entity = toCreateEntity(request);
        fillAuditOnCreate(entity);
        baseMapper.insert(entity);
        afterCreate(entity);
        return toDTO(entity);
    }

    @Transactional
    public D update(Long id, U request) {
        E entity = findById(id);
        beforeUpdate(request, entity);
        applyUpdate(request, entity);
        fillAuditOnUpdate(entity);
        baseMapper.updateById(entity);
        return toDTO(entity);
    }

    @Transactional
    public void delete(Long id) {
        E entity = findById(id);
        beforeDelete(entity);
        baseMapper.deleteById(id);
        afterDelete(entity);
    }

    @Transactional(readOnly = true)
    public D getOne(Long id) {
        return toDTO(findById(id));
    }

    // ==================== 通用工具 ====================

    protected E findById(Long id) {
        E entity = baseMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ApiCode.NOT_FOUND,
                    resourceName() + "不存在: id=" + id);
        }
        return entity;
    }

    /**
     * 审计字段填充（兜底逻辑）。MetaObjectHandler 的 strictInsertFill 只填空值，二者互不冲突。
     */
    protected void fillAuditOnCreate(E entity) {
        if (entity instanceof HasAudit audit) {
            LocalDateTime now = LocalDateTime.now();
            if (audit.getCreatedAt() == null) audit.setCreatedAt(now);
            if (audit.getUpdatedAt() == null) audit.setUpdatedAt(now);
        }
    }

    protected void fillAuditOnUpdate(E entity) {
        if (entity instanceof HasAudit audit) {
            audit.setUpdatedAt(LocalDateTime.now());
        }
    }
}
