package io.github.kevin.shellforge.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.converter.QuickCommandGroupConvertMapper;
import io.github.kevin.shellforge.entity.QuickCommand;
import io.github.kevin.shellforge.entity.QuickCommandGroup;
import io.github.kevin.shellforge.mapper.QuickCommandMapper;
import io.github.kevin.shellforge.service.QuickCommandGroupService;
import io.github.kevin.shellforge.service.base.AbstractCrudService;
import io.github.kevin.shellforge.web.dto.QuickCommandGroupCreateRequest;
import io.github.kevin.shellforge.web.dto.QuickCommandGroupDTO;
import io.github.kevin.shellforge.web.dto.QuickCommandGroupUpdateRequest;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 快速命令分组业务服务实现（继承 {@link AbstractCrudService}：name 唯一 + 多租户 userId 隔离）。
 *
 * <p>通用 CRUD 复用基类模板；差异逻辑：beforeCreate 校验 name 唯一；beforeDelete 校验命令数为 0；
 * toCreateEntity 注入当前用户 userId。自定义 {@code list}。
 */
@Service
@RequiredArgsConstructor
public class QuickCommandGroupServiceImpl
        extends AbstractCrudService<QuickCommandGroup, QuickCommandGroupDTO,
        QuickCommandGroupCreateRequest, QuickCommandGroupUpdateRequest>
        implements QuickCommandGroupService {

    private final QuickCommandMapper commandMapper;
    private final QuickCommandGroupConvertMapper quickCommandGroupConvertMapper;

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "快捷命令分组";
    }

    @Override
    protected QuickCommandGroupDTO toDTO(QuickCommandGroup group) {
        return quickCommandGroupConvertMapper.toDTO(group);
    }

    @Override
    protected QuickCommandGroup toCreateEntity(QuickCommandGroupCreateRequest request) {
        QuickCommandGroup group = quickCommandGroupConvertMapper.toEntity(request);
        group.setUserId(currentUserId());
        if (group.getStatus() == null) {
            group.setStatus(1);
        }
        return group;
    }

    @Override
    protected void applyUpdate(QuickCommandGroupUpdateRequest request, QuickCommandGroup group) {
        quickCommandGroupConvertMapper.applyUpdate(request, group);
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeCreate(QuickCommandGroupCreateRequest request) {
        if (baseMapper.selectOne(
                new LambdaQueryWrapper<QuickCommandGroup>().eq(QuickCommandGroup::getName, request.getName()))
                != null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "分组名称已存在: " + request.getName());
        }
    }

    @Override
    protected void beforeUpdate(QuickCommandGroupUpdateRequest request, QuickCommandGroup group) {
        if (request.getName() != null) {
            QuickCommandGroup duplicate = baseMapper.selectOne(
                    new LambdaQueryWrapper<QuickCommandGroup>().eq(QuickCommandGroup::getName, request.getName()));
            if (duplicate != null && !duplicate.getId().equals(group.getId())) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "分组名称已存在: " + request.getName());
            }
        }
    }

    @Override
    protected void beforeDelete(QuickCommandGroup group) {
        Long commandCount = commandMapper.selectCount(
                new LambdaQueryWrapper<QuickCommand>().eq(QuickCommand::getGroupId, group.getId()));
        if (commandCount != null && commandCount > 0) {
            throw new BusinessException(
                    ApiCode.VALIDATION_ERROR, "该分组下仍有 " + commandCount + " 条命令，无法删除，请先清空");
        }
    }

    // ==================== 接口特有方法 ====================

    @Override
    @Transactional(readOnly = true)
    public QuickCommandGroupDTO get(Long id) {
        return getOne(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuickCommandGroupDTO> list() {
        return baseMapper.selectList(new LambdaQueryWrapper<QuickCommandGroup>()
                .eq(QuickCommandGroup::getUserId, currentUserId())
                .orderByAsc(QuickCommandGroup::getSort).orderByDesc(QuickCommandGroup::getId))
                .stream()
                .map(this::toDTO)
                .toList();
    }

    private Long currentUserId() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            // 未登录场景
        }
        return null;
    }
}
