package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.SshKnownHostService;
import io.github.kevin.codify.web.dto.req.SshKnownHostRequest;
import io.github.kevin.codify.web.vo.SshKnownHostVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** SSH/SFTP 主机密钥管理；首次信任和轮换必须由显式管理员操作完成。 */
@RestController
@RequestMapping("/api/ssh-known-hosts")
@Validated
@RequiredArgsConstructor
public class SshKnownHostController {

    private final SshKnownHostService knownHostService;

    @SaCheckPermission("ssh-known-host:list")
    @GetMapping
    public R<List<SshKnownHostVO>> list() {
        return R.ok(knownHostService.list());
    }

    @SaCheckPermission("ssh-known-host:list")
    @GetMapping("/{id}")
    public R<SshKnownHostVO> get(@PathVariable Long id) {
        return R.ok(knownHostService.get(id));
    }

    @SaCheckPermission("ssh-known-host:manage")
    @OperationLog(type = OperTypeEnum.ADD, value = "登记SSH主机密钥", menuName = "主机密钥管理")
    @PostMapping
    public R<SshKnownHostVO> register(@Valid @RequestBody SshKnownHostRequest request) {
        return R.ok(knownHostService.register(request, StpUtil.getLoginIdAsLong()));
    }

    @SaCheckPermission("ssh-known-host:manage")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "轮换SSH主机密钥", menuName = "主机密钥管理")
    @PutMapping("/{id}")
    public R<SshKnownHostVO> update(
            @PathVariable Long id, @Valid @RequestBody SshKnownHostRequest request) {
        return R.ok(knownHostService.update(id, request, StpUtil.getLoginIdAsLong()));
    }

    @SaCheckPermission("ssh-known-host:manage")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除SSH主机密钥", menuName = "主机密钥管理")
    @DeleteMapping("/{id}")
    public R<Void> delete(
            @PathVariable Long id,
            @RequestParam @NotBlank String expectedCurrentFingerprint,
            @RequestParam @NotBlank @Size(max = 512) String reason) {
        knownHostService.delete(id, expectedCurrentFingerprint, reason, StpUtil.getLoginIdAsLong());
        return R.ok();
    }
}
