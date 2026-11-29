package io.github.kevin.codify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.codify.common.PageResult;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.OrganizationConvertMapper;
import io.github.kevin.codify.entity.Organization;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.OrganizationMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.mapper.projection.OrgUserCountProjection.Row;
import io.github.kevin.codify.service.OrganizationService;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.web.dto.req.OrganizationCreateRequest;
import io.github.kevin.codify.web.dto.resp.OrganizationDTO;
import io.github.kevin.codify.web.dto.req.OrganizationUpdateRequest;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 组织业务服务实现。
 *
 * <p>继承 {@link AbstractCrudService} 复用通用 CRUD 模板；差异逻辑（编码唯一性校验、删除前校验归属用户数、
 * userCount 批量回填防 N+1）通过钩子方法与自定义方法实现。列表/分页一次性聚合各组织下的用户数
 * （{@code GROUP BY org_id}），避免 N+1 查询。
 */
@Service
public class OrganizationServiceImpl
        extends AbstractCrudService<Organization, OrganizationDTO, OrganizationCreateRequest, OrganizationUpdateRequest>
        implements OrganizationService {

    /** 独立的用户 Mapper，用于统计各组织归属用户数（非本实体主 Mapper）。 */
    private final UserMapper userMapper;
    private final OrganizationConvertMapper orgConvertMapper;

    public OrganizationServiceImpl(OrganizationMapper mapper, UserMapper userMapper,
                                   OrganizationConvertMapper orgConvertMapper) {
        super(mapper);
        this.userMapper = userMapper;
        this.orgConvertMapper = orgConvertMapper;
    }

    // ==================== 抽象方法实现 ====================

    @Override
    protected String resourceName() {
        return "组织";
    }

    @Override
    protected OrganizationDTO toDTO(Organization org) {
        OrganizationDTO dto = orgConvertMapper.toDTO(org);
        dto.setUserCount(userCountOf(org.getId()));
        return dto;
    }

    @Override
    protected Organization toCreateEntity(OrganizationCreateRequest request) {
        Organization org = orgConvertMapper.toEntity(request);
        if (org.getStatus() == null) {
            org.setStatus(1);
        }
        return org;
    }

    @Override
    protected void applyUpdate(OrganizationUpdateRequest request, Organization org) {
        orgConvertMapper.applyUpdate(request, org);
    }

    // ==================== 钩子方法 ====================

    @Override
    protected void beforeCreate(OrganizationCreateRequest request) {
        boolean exists = baseMapper.exists(
                new LambdaQueryWrapper<Organization>().eq(Organization::getCode, request.getCode()));
        if (exists) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "组织编码已存在: " + request.getCode());
        }
    }

    @Override
    protected void beforeUpdate(OrganizationUpdateRequest request, Organization org) {
        // 仅当 code 发生变化且冲突时才报错
        if (request.getCode() != null && !request.getCode().equals(org.getCode())) {
            boolean exists = baseMapper.exists(
                    new LambdaQueryWrapper<Organization>().eq(Organization::getCode, request.getCode()));
            if (exists) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR,
                        "组织编码已存在: " + request.getCode());
            }
        }
    }

    @Override
    protected void beforeDelete(Organization org) {
        long userCount = userCountOf(org.getId());
        if (userCount > 0) {
            throw new BusinessException(ApiCode.NOT_FOUND,
                    "组织下仍有 " + userCount + " 名用户，无法删除");
        }
    }

    // ==================== 接口特有方法 ====================

    @Override
    @Transactional(readOnly = true)
    public OrganizationDTO get(Long id) {
        return getOne(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrganizationDTO> listByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return baseMapper.selectBatchIds(ids).stream().map(orgConvertMapper::toDTO).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<OrganizationDTO> page(String keyword, long current, long size) {
        LambdaQueryWrapper<Organization> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(Organization::getName, keyword)
                    .or()
                    .like(Organization::getCode, keyword));
        }
        wrapper.orderByDesc(Organization::getId);

        IPage<Organization> page = page(current, size, wrapper);
        Page<OrganizationDTO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(toDTOList(page.getRecords()));
        return PageResult.of(result);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrganizationDTO> list() {
        List<Organization> orgs = baseMapper.selectList(
                new LambdaQueryWrapper<Organization>().orderByDesc(Organization::getId));
        return toDTOList(orgs);
    }

    // ==================== 私有方法 ====================

    /** 统计指定组织下的用户数（user.org_id = id）。 */
    private long userCountOf(Long orgId) {
        return userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getOrgId, orgId));
    }

    /** 批量统计各组织用户数，返回 orgId -> 用户数 映射。 */
    private Map<Long, Long> userCountMap() {
        Map<Long, Long> counts = new java.util.HashMap<>();
        for (Row row : userMapper.countByOrganization()) {
            counts.put(row.getOrgId(), row.getCnt());
        }
        return counts;
    }

    /** 批量转换 + 一次分组查询填充各组织用户数（解决逐条 toDTO 的 N+1 问题）。 */
    @Override
    protected List<OrganizationDTO> toDTOList(List<Organization> orgs) {
        if (orgs == null || orgs.isEmpty()) {
            return List.of();
        }

        List<OrganizationDTO> dtos = orgs.stream()
                .map(orgConvertMapper::toDTO)
                .toList();

        Map<Long, Long> countMap = userCountMap();
        dtos.forEach(dto -> dto.setUserCount(countMap.getOrDefault(dto.getId(), 0L)));

        return dtos;
    }
}
