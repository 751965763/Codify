package [( ${names.packageName} )];

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.common.annotation.OperationLog;
import io.github.kevin.shellforge.common.enums.OperTypeEnum;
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
public class [( ${names.pascalName} )]Controller {

    private final [( ${names.pascalName} )]Service service;

    @SaCheckPermission("[( ${names.permissionPrefix} )]:list")
    @GetMapping("/[(${names.restResource})]")
    public R<IPage<[( ${names.pascalName} )]DTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return R.ok(service.page(keyword, current, size));
    }

    @SaCheckPermission("[( ${names.permissionPrefix} )]:list")
    @GetMapping("/[(${names.restResource})]/all")
    public R<List<[( ${names.pascalName} )]DTO>> all() {
        return R.ok(service.list());
    }

    @SaCheckPermission("[( ${names.permissionPrefix} )]:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增[( ${names.menuName} )]", menuName = "[( ${names.menuName} )]")
    @PostMapping("/[(${names.restResource})]")
    public R<[( ${names.pascalName} )]DTO> create(@Valid @RequestBody [( ${names.pascalName} )]CreateRequest request) {
        return R.ok(service.create(request));
    }

    @SaCheckPermission("[( ${names.permissionPrefix} )]:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改[( ${names.menuName} )]", menuName = "[( ${names.menuName} )]")
    @PutMapping("/[(${names.restResource})]/{id}")
    public R<[( ${names.pascalName} )]DTO> update(@PathVariable Long id, @Valid @RequestBody [( ${names.pascalName} )]UpdateRequest request) {
        return R.ok(service.update(id, request));
    }

    @SaCheckPermission("[( ${names.permissionPrefix} )]:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除[( ${names.menuName} )]", menuName = "[( ${names.menuName} )]")
    @DeleteMapping("/[(${names.restResource})]/{id}")
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.ok();
    }
}
