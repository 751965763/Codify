package io.github.kevin.shellforge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.converter.QuickCommandConvertMapper;
import io.github.kevin.shellforge.entity.QuickCommand;
import io.github.kevin.shellforge.mapper.QuickCommandGroupMapper;
import io.github.kevin.shellforge.service.QuickCommandService;
import io.github.kevin.shellforge.service.base.AbstractCrudService;
import io.github.kevin.shellforge.web.dto.QuickCommandCreateRequest;
import io.github.kevin.shellforge.web.dto.QuickCommandDTO;
import io.github.kevin.shellforge.web.dto.QuickCommandUpdateRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 快速命令业务服务实现（继承 {@link AbstractCrudService}：服务端 IPage 分页 + 分组存在性校验）。
 *
 * <p>通用 CRUD 复用基类模板；差异逻辑：beforeCreate / beforeUpdate 校验所属分组存在；自定义 {@code page} 实现
 * 按分组 / 关键字分页搜索。无级联删除，beforeDelete 为空。
 */
@Service
@RequiredArgsConstructor
public class QuickCommandServiceImpl
        extends AbstractCrudService<QuickCommand, QuickCommandDTO, QuickCommandCreateRequest, QuickCommandUpdateRequest>
        implements QuickCommandService {

    private final QuickCommandGroupMapper groupMapper;
    private final QuickCommandConvertMapper quickCommandConvertMapper;

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "快捷命令";
    }

    @Override
    protected QuickCommandDTO toDTO(QuickCommand command) {
        return quickCommandConvertMapper.toDTO(command);
    }

    @Override
    protected QuickCommand toCreateEntity(QuickCommandCreateRequest request) {
        QuickCommand command = quickCommandConvertMapper.toEntity(request);
        if (command.getStatus() == null) {
            command.setStatus(1);
        }
        return command;
    }

    @Override
    protected void applyUpdate(QuickCommandUpdateRequest request, QuickCommand command) {
        quickCommandConvertMapper.applyUpdate(request, command);
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeCreate(QuickCommandCreateRequest request) {
        if (groupMapper.selectById(request.getGroupId()) == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "所属分组不存在: " + request.getGroupId());
        }
    }

    @Override
    protected void beforeUpdate(QuickCommandUpdateRequest request, QuickCommand command) {
        if (request.getGroupId() != null) {
            if (groupMapper.selectById(request.getGroupId()) == null) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "所属分组不存在: " + request.getGroupId());
            }
        }
    }

    // ==================== 接口特有方法 ====================

    @Override
    @Transactional(readOnly = true)
    public IPage<QuickCommandDTO> page(Long groupId, String keyword, long current, long size) {
        LambdaQueryWrapper<QuickCommand> wrapper = new LambdaQueryWrapper<>();
        if (groupId != null) {
            wrapper.eq(QuickCommand::getGroupId, groupId);
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(QuickCommand::getName, keyword)
                    .or()
                    .like(QuickCommand::getContent, keyword));
        }
        wrapper.orderByAsc(QuickCommand::getGroupId)
                .orderByAsc(QuickCommand::getSort)
                .orderByDesc(QuickCommand::getId);
        IPage<QuickCommand> page = baseMapper.selectPage(new Page<>(current, size), wrapper);

        IPage<QuickCommandDTO> result = new Page<>(current, size, page.getTotal());
        result.setRecords(page.getRecords().stream()
                .map(this::toDTO)
                .toList());
        return result;
    }
}
