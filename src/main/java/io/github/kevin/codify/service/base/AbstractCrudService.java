package io.github.kevin.codify.service.base;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.HasAudit;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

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
public abstract class AbstractCrudService<E, D, C, U> {

    /**
     * 由子类构造器显式注入与泛型 E 对应的主 Mapper（如 Role → RoleMapper）。
     */
    protected final BaseMapper<E> baseMapper;

    protected AbstractCrudService(BaseMapper<E> baseMapper) {
        this.baseMapper = baseMapper;
    }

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

    /** 更新后处理，可访问原始更新请求。 */
    protected void afterUpdate(E entity, U request) {}

    /**
     * 实体列表批量转换为 DTO。默认逐条调用 {@link #toDTO(Object)}；
     * 需要批量回填关联字段的子类应重写此方法，避免列表/分页产生 N+1 查询。
     */
    protected List<D> toDTOList(List<E> entities) {
        if (entities == null || entities.isEmpty()) {
            return List.of();
        }
        return entities.stream().map(this::toDTO).toList();
    }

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
        afterUpdate(entity, request);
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

    /**
     * 通用分页查询模板，每页大小钳制在 1..100，避免调用方绕过分页上限。
     */
    @Transactional(readOnly = true)
    protected IPage<E> page(long current, long size, Wrapper<E> wrapper) {
        long pageCurrent = Math.max(1, current);
        long boundedSize = Math.max(1, Math.min(size, 100));
        return baseMapper.selectPage(new Page<>(pageCurrent, boundedSize), wrapper);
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
