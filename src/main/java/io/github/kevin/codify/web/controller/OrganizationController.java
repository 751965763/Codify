package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.OrganizationService;
import io.github.kevin.codify.web.dto.req.OrganizationCreateRequest;
import io.github.kevin.codify.web.dto.resp.OrganizationDTO;
import io.github.kevin.codify.web.dto.req.OrganizationUpdateRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

/**
 * 组织管理控制器。
 *
 * <p>提供组织分页/列表/创建/更新/删除。写操作受 Sa-Token 权限注解保护
 * （{@code organization:list/add/update/delete}）。删除前由 service 校验归属用户数。
 */
@Validated
@RestController
@RequestMapping("/api/organizations")
@RequiredArgsConstructor
public class OrganizationController {

    private final OrganizationService organizationService;

    @SaCheckPermission("organization:list")
    @GetMapping
    public R<PageResult<OrganizationDTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size) {
        return R.ok(organizationService.page(keyword, current, size));
    }

    @SaCheckPermission("organization:list")
    @GetMapping("/all")
    public R<List<OrganizationDTO>> all() {
        return R.ok(organizationService.list());
    }

    @SaCheckPermission("organization:list")
    @GetMapping("/{id}")
    public R<OrganizationDTO> detail(@PathVariable Long id) {
        return R.ok(organizationService.get(id));
    }

    @SaCheckPermission("organization:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增组织", menuName = "组织管理")
    @PostMapping
    public R<OrganizationDTO> create(@Valid @RequestBody OrganizationCreateRequest request) {
        return R.ok(organizationService.create(request));
    }

    @SaCheckPermission("organization:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改组织", menuName = "组织管理",
            beforeState = "@organizationServiceImpl.get(#p0).status", afterState = "#result.data.status")
    @PutMapping("/{id}")
    public R<OrganizationDTO> update(
            @PathVariable Long id, @Valid @RequestBody OrganizationUpdateRequest request) {
        return R.ok(organizationService.update(id, request));
    }

    @SaCheckPermission("organization:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除组织", menuName = "组织管理")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        organizationService.delete(id);
        return R.ok();
    }
}
