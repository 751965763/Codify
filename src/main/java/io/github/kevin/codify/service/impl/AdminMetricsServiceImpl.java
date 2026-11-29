package io.github.kevin.codify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.enums.HelpRequestStatus;
import io.github.kevin.codify.entity.BrowserError;
import io.github.kevin.codify.entity.CodeSnapshot;
import io.github.kevin.codify.entity.HelpRequest;
import io.github.kevin.codify.entity.Workspace;
import io.github.kevin.codify.mapper.BrowserErrorMapper;
import io.github.kevin.codify.mapper.CodeSnapshotMapper;
import io.github.kevin.codify.mapper.HelpRequestMapper;
import io.github.kevin.codify.mapper.ShareLinkMapper;
import io.github.kevin.codify.mapper.WorkspaceMapper;
import io.github.kevin.codify.service.AdminMetricsCounters;
import io.github.kevin.codify.service.AdminMetricsService;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminMetricsServiceImpl implements AdminMetricsService {

    private final WorkspaceMapper workspaceMapper;
    private final CodeSnapshotMapper snapshotMapper;
    private final BrowserErrorMapper browserErrorMapper;
    private final ShareLinkMapper shareLinkMapper;
    private final HelpRequestMapper helpRequestMapper;

    @Override
    public void incrementPreviewRequest() {
        AdminMetricsCounters.incrementPreviewRequest();
    }

    @Override
    public void incrementPreviewError() {
        AdminMetricsCounters.incrementPreviewError();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> metrics() {
        Map<String, Object> result = new LinkedHashMap<>();
        LocalDateTime now = LocalDateTime.now();
        result.put("onlineEditing", workspaceMapper.selectCount(
                new LambdaQueryWrapper<Workspace>().gt(Workspace::getLastActiveAt, now.minusMinutes(5))));
        long requests = AdminMetricsCounters.previewRequests();
        long errors = AdminMetricsCounters.previewErrors();
        result.put("previewRequests", requests);
        result.put("previewErrors", errors);
        result.put("previewErrorRate", rate(errors, requests));
        long snapshotTotal = snapshotMapper.selectCount(new LambdaQueryWrapper<CodeSnapshot>()
                .in(CodeSnapshot::getArchiveStatus, "DONE", "FAILED"));
        long snapshotFailed = snapshotMapper.selectCount(new LambdaQueryWrapper<CodeSnapshot>()
                .eq(CodeSnapshot::getArchiveStatus, "FAILED"));
        result.put("snapshotTotal", snapshotTotal);
        result.put("snapshotFailed", snapshotFailed);
        result.put("snapshotFailRate", rate(snapshotFailed, snapshotTotal));
        result.put("browserErrors24h", browserErrorMapper.selectCount(
                new LambdaQueryWrapper<BrowserError>().ge(BrowserError::getCapturedAt, now.minusHours(24))));
        result.put("shareViewCount", shareLinkMapper.sumViewCount());
        result.put("helpPending", helpRequestMapper.selectCount(new LambdaQueryWrapper<HelpRequest>()
                .eq(HelpRequest::getStatus, HelpRequestStatus.PENDING.getValue())));
        return result;
    }

    private double rate(long numerator, long denominator) {
        return denominator == 0 ? 0.0 : Math.round(numerator * 10000.0) / denominator / 10000.0;
    }
}
