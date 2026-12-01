package io.github.kevin.codify.workspace;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.WorkspaceMapper;
import io.github.kevin.codify.mapper.projection.WorkspacePreviewTarget;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WorkspacePreviewBackfillService {

    private final WorkspaceMapper workspaceMapper;
    private final PreviewProperties previewProperties;

    @Transactional
    public Result backfillBatch(long afterId) {
        List<WorkspacePreviewTarget> targets = workspaceMapper.selectPreviewTargets(afterId, 500);
        if (targets.isEmpty()) {
            return new Result(afterId, 0, true);
        }
        int changed = 0;
        for (WorkspacePreviewTarget target : targets) {
            if (target.namespace() == null || target.namespace().isBlank()) {
                continue;
            }
            String expected = previewProperties.getUrlTemplate().replace("{namespace}", target.namespace());
            if (!expected.equals(target.previewDomain())) {
                workspaceMapper.update(null, new LambdaUpdateWrapper<Workspace>()
                        .eq(Workspace::getId, target.id()).set(Workspace::getPreviewDomain, expected));
                changed++;
            }
        }
        return new Result(targets.getLast().id(), changed, targets.size() < 500);
    }

    public record Result(long nextId, int changed, boolean finished) {
    }
}
