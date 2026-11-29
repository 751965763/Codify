package ${names.rootPackage}.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.${names.pascalName}Service;
import io.github.kevin.codify.web.dto.req.${names.pascalName}CreateRequest;
import io.github.kevin.codify.web.dto.req.${names.pascalName}UpdateRequest;
import io.github.kevin.codify.web.dto.resp.${names.pascalName}DTO;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ${names.pascalName}Controller {

    private final ${names.pascalName}Service service;

    @SaCheckPermission("${names.permissionPrefix}:list")
    @GetMapping("/${names.restResource}")
    public R<PageResult<${names.pascalName}DTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return R.ok(service.page(keyword, current, size));
    }

    @SaCheckPermission("${names.permissionPrefix}:list")
    @GetMapping("/${names.restResource}/all")
    public R<List<${names.pascalName}DTO>> all() {
        return R.ok(service.list());
    }

    @SaCheckPermission("${names.permissionPrefix}:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增${esc.javaString(names.menuName)}", menuName = "${esc.javaString(names.menuName)}")
    @PostMapping("/${names.restResource}")
    public R<${names.pascalName}DTO> create(@Valid @RequestBody ${names.pascalName}CreateRequest request) {
        return R.ok(service.create(request));
    }

    @SaCheckPermission("${names.permissionPrefix}:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改${esc.javaString(names.menuName)}", menuName = "${esc.javaString(names.menuName)}")
    @PutMapping("/${names.restResource}/{id}")
    public R<${names.pascalName}DTO> update(@PathVariable Long id,
            @Valid @RequestBody ${names.pascalName}UpdateRequest request) {
        return R.ok(service.update(id, request));
    }

    @SaCheckPermission("${names.permissionPrefix}:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除${esc.javaString(names.menuName)}", menuName = "${esc.javaString(names.menuName)}")
    @DeleteMapping("/${names.restResource}/{id}")
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.ok();
    }
}
