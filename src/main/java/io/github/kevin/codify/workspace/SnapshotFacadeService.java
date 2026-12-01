package io.github.kevin.codify.workspace;

import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.web.dto.resp.SnapshotArchiveDTO;
import io.github.kevin.codify.web.dto.req.SnapshotCreateRequest;
import io.github.kevin.codify.web.dto.resp.SnapshotCreateResultDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotFileContentDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotFileDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotRollbackDTO;
import io.github.kevin.codify.web.dto.resp.GiteaRepositoryDTO;
import java.util.List;

/** Authorized, DTO-only snapshot boundary for web controllers. */
public interface SnapshotFacadeService {
    PageResult<SnapshotDTO> page(Long workspaceId, long current, long size);

    SnapshotCreateResultDTO create(SnapshotCreateRequest request);

    List<SnapshotService.DiffEntryDto> diff(Long id, Long targetId);

    SnapshotFileContentDTO readFileAt(Long id, String path);

    List<SnapshotFileDTO> listFilesAt(Long id);

    SnapshotRollbackDTO rollback(Long id);

    SnapshotArchiveDTO archive(Long id);

    GiteaRepositoryDTO giteaRepository(Long workspaceId);
}
