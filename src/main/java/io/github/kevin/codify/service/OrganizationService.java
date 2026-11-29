package io.github.kevin.codify.service;

import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.web.dto.req.OrganizationCreateRequest;
import io.github.kevin.codify.web.dto.resp.OrganizationDTO;
import io.github.kevin.codify.web.dto.req.OrganizationUpdateRequest;
import java.util.Collection;
import java.util.List;

/**
 * 组织业务服务接口。
 */
public interface OrganizationService {

    /** 分页查询组织（按名称/编码关键字模糊搜索，并回填各组织用户数）。 */
    PageResult<OrganizationDTO> page(String keyword, long current, long size);

    /** 全部组织列表（用户表单下拉用，含用户数）。 */
    List<OrganizationDTO> list();

    /** 按 id 查询组织（不存在抛 NOT_FOUND）。 */
    OrganizationDTO get(Long id);

    /** 批量读取基础组织投影，不加载用户计数。 */
    List<OrganizationDTO> listByIds(Collection<Long> ids);

    /** 创建组织（校验编码唯一）。 */
    OrganizationDTO create(OrganizationCreateRequest request);

    /** 更新组织（部分更新，字段可空）。 */
    OrganizationDTO update(Long id, OrganizationUpdateRequest request);

    /**
     * 删除组织。
     *
     * <p>若组织下仍有用户（{@code user.org_id} 指向该组织），拒绝删除并提示剩余用户数。
     */
    void delete(Long id);
}
