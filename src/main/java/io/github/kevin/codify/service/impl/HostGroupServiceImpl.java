package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.HostGroupConvertMapper;
import io.github.kevin.codify.entity.Host;
import io.github.kevin.codify.entity.HostGroup;
import io.github.kevin.codify.mapper.HostGroupMapper;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.service.HostGroupService;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.web.dto.req.HostGroupCreateRequest;
import io.github.kevin.codify.web.dto.resp.HostGroupDTO;
import io.github.kevin.codify.web.dto.req.HostGroupUpdateRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 主机分组业务服务实现（继承 {@link AbstractCrudService}：树形自关联 + 多租户 userId 隔离）。
 *
 * <p>{@code tree()} 基于 {@code parent_id} 构建嵌套 {@code children} 结构供前端树渲染；
 * 删除分组前校验是否存在子分组或主机，存在则拒绝删除。所有查询按当前登录用户的 {@code userId} 过滤。
 */
@Service
public class HostGroupServiceImpl
        extends AbstractCrudService<HostGroup, HostGroupDTO, HostGroupCreateRequest, HostGroupUpdateRequest>
        implements HostGroupService {

    private final HostMapper hostMapper;
    private final HostGroupConvertMapper hostGroupConvertMapper;

    public HostGroupServiceImpl(HostGroupMapper mapper, HostMapper hostMapper,
                                HostGroupConvertMapper hostGroupConvertMapper) {
        super(mapper);
        this.hostMapper = hostMapper;
        this.hostGroupConvertMapper = hostGroupConvertMapper;
    }

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "主机分组";
    }

    @Override
    protected HostGroupDTO toDTO(HostGroup group) {
        HostGroupDTO dto = hostGroupConvertMapper.toDTO(group);
        dto.setChildren(new ArrayList<>());
        return dto;
    }

    @Override
    protected HostGroup toCreateEntity(HostGroupCreateRequest request) {
        HostGroup group = hostGroupConvertMapper.toEntity(request);
        group.setUserId(currentUserId());
        if (group.getStatus() == null) {
            group.setStatus(1);
        }
        return group;
    }

    @Override
    protected void applyUpdate(HostGroupUpdateRequest request, HostGroup group) {
        hostGroupConvertMapper.applyUpdate(request, group);
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeCreate(HostGroupCreateRequest request) {
        if (request.getParentId() != null
                && baseMapper.selectById(request.getParentId()) == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "父级分组不存在: " + request.getParentId());
        }
    }

    @Override
    protected void beforeUpdate(HostGroupUpdateRequest request, HostGroup group) {
        if (request.getParentId() != null) {
            if (request.getParentId().equals(group.getId())) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "父级分组不能指向自身");
            }
            if (baseMapper.selectById(request.getParentId()) == null) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "父级分组不存在: " + request.getParentId());
            }
        }
    }

    @Override
    protected void beforeDelete(HostGroup group) {
        Long childGroupCount = baseMapper.selectCount(
                new LambdaQueryWrapper<HostGroup>().eq(HostGroup::getParentId, group.getId()));
        if (childGroupCount != null && childGroupCount > 0) {
            throw new BusinessException(
                    ApiCode.VALIDATION_ERROR,
                    "该分组下仍有 " + childGroupCount + " 个子分组，无法删除，请先迁移或清空");
        }
        Long hostCount = hostMapper.selectCount(
                new LambdaQueryWrapper<Host>().eq(Host::getGroupId, group.getId()));
        if (hostCount != null && hostCount > 0) {
            throw new BusinessException(
                    ApiCode.VALIDATION_ERROR,
                    "该分组下仍有 " + hostCount + " 台主机，无法删除，请先迁移或清空");
        }
    }

    // ==================== 接口特有方法 ====================

    @Override
    @Transactional(readOnly = true)
    public HostGroupDTO get(Long id) {
        return getOne(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HostGroupDTO> list() {
        return toDTOList(baseMapper.selectList(new LambdaQueryWrapper<HostGroup>()
                .eq(HostGroup::getUserId, currentUserId())
                .orderByAsc(HostGroup::getSort).orderByAsc(HostGroup::getId)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<HostGroupDTO> tree() {
        List<HostGroup> all = baseMapper.selectList(new LambdaQueryWrapper<HostGroup>()
                .eq(HostGroup::getUserId, currentUserId())
                .orderByAsc(HostGroup::getSort).orderByAsc(HostGroup::getId));
        // 先构建 id -> DTO 映射（children 已初始化为空列表）
        Map<Long, HostGroupDTO> dtoMap = new LinkedHashMap<>();
        for (HostGroup group : all) {
            dtoMap.put(group.getId(), toDTO(group));
        }
        // 再按 parent_id 挂载：有父节点则挂到父的 children，否则为根
        List<HostGroupDTO> roots = new ArrayList<>();
        for (HostGroup group : all) {
            HostGroupDTO dto = dtoMap.get(group.getId());
            if (group.getParentId() != null && dtoMap.containsKey(group.getParentId())) {
                dtoMap.get(group.getParentId()).getChildren().add(dto);
            } else {
                roots.add(dto);
            }
        }
        return roots;
    }

    private Long currentUserId() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            // 未登录场景，返回 null
        }
        return null;
    }
}
