package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.workspace.SnapshotFacadeService;
import io.github.kevin.codify.workspace.SnapshotService;
import io.github.kevin.codify.web.dto.resp.SnapshotArchiveDTO;
import io.github.kevin.codify.web.dto.req.SnapshotCreateRequest;
import io.github.kevin.codify.web.dto.resp.SnapshotCreateResultDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotFileContentDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotFileDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotRollbackDTO;
import io.github.kevin.codify.web.dto.resp.GiteaRepositoryDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

/**
 * 快照 REST 控制器。本人可读写，任课教师只读，super-admin 可访问全部。
 */
@Validated
@RestController
@RequestMapping("/api/v1/snapshots")
@RequiredArgsConstructor
public class SnapshotController {

    private final SnapshotFacadeService snapshotFacadeService;

    @SaCheckPermission("self:snapshot:manage")
    @GetMapping
    public R<PageResult<SnapshotDTO>> page(
            @RequestParam Long workspaceId,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) long size) {
        return R.ok(snapshotFacadeService.page(workspaceId, page, size));
    }

    @SaCheckPermission("self:snapshot:manage")
    @OperationLog(type = OperTypeEnum.ADD, value = "创建代码快照", menuName = "Coding工作台")
    @PostMapping
    public R<SnapshotCreateResultDTO> create(@Valid @RequestBody SnapshotCreateRequest request) {
        return R.ok(snapshotFacadeService.create(request));
    }

    @SaCheckPermission("self:snapshot:manage")
    @GetMapping("/{id}/diff")
    public R<List<SnapshotService.DiffEntryDto>> diff(
            @PathVariable Long id, @RequestParam Long targetId) {
        return R.ok(snapshotFacadeService.diff(id, targetId));
    }

    @SaCheckPermission("self:snapshot:manage")
    @GetMapping("/{id}/files")
    public R<SnapshotFileContentDTO> readFileAt(@PathVariable Long id, @RequestParam String path) {
        return R.ok(snapshotFacadeService.readFileAt(id, path));
    }

    @SaCheckPermission("self:snapshot:manage")
    @GetMapping("/{id}/file-list")
    public R<List<SnapshotFileDTO>> listFilesAt(@PathVariable Long id) {
        return R.ok(snapshotFacadeService.listFilesAt(id));
    }

    @SaCheckPermission("self:snapshot:manage")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "回滚代码快照", menuName = "Coding工作台")
    @PostMapping("/{id}/rollback")
    public R<SnapshotRollbackDTO> rollback(@PathVariable Long id) {
        return R.ok(snapshotFacadeService.rollback(id));
    }

    @SaCheckPermission("self:snapshot:manage")
    @GetMapping("/gitea-repository")
    public R<GiteaRepositoryDTO> giteaRepository(@RequestParam Long workspaceId) {
        return R.ok(snapshotFacadeService.giteaRepository(workspaceId));
    }

    @SaCheckPermission("self:snapshot:manage")
    @GetMapping("/{id}/archive")
    public ResponseEntity<byte[]> archive(@PathVariable Long id) {
        SnapshotArchiveDTO archive = snapshotFacadeService.archive(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + archive.filename() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(archive.content());
    }
}
