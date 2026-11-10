package io.github.kevin.shellforge.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.converter.ExamRecordConvertMapper;
import io.github.kevin.shellforge.converter.ExamRecordConvertMapperImpl;
import io.github.kevin.shellforge.entity.ExamQuestion;
import io.github.kevin.shellforge.entity.ExamRecord;
import io.github.kevin.shellforge.entity.Host;
import io.github.kevin.shellforge.mapper.ExamQuestionMapper;
import io.github.kevin.shellforge.mapper.ExamRecordMapper;
import io.github.kevin.shellforge.mapper.HostMapper;
import io.github.kevin.shellforge.mapper.OrganizationMapper;
import io.github.kevin.shellforge.mapper.ScoreAdjustLogMapper;
import io.github.kevin.shellforge.mapper.UserMapper;
import io.github.kevin.shellforge.service.ExamGradeService;
import io.github.kevin.shellforge.service.PracticeService;
import io.github.kevin.shellforge.web.dto.ExamRecordDTO;
import io.github.kevin.shellforge.web.dto.FinishPracticeRequest;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * V16 暂存练习 + startExam 复用未完成记录 单元测试（纯 JUnit5 + Mockito，不依赖数据库）。
 *
 * <p>覆盖：
 * <ul>
 *   <li>saveDraft 校验链：不存在/越权/考试凭证/已提交；</li>
 *   <li>saveDraft 落库：LambdaUpdateWrapper 只 set 凭证两字段 + updatedAt，
 *       绝不动 status/endTime/durationSec/finishTime；</li>
 *   <li>saveDraft 允许两者皆空（空 = 清空草稿）与凭证口径（URL 前缀/张数上限）；</li>
 *   <li>startExam 复用 IN_PROGRESS 记录（不 insert）与未命中时新建。</li>
 * </ul>
 *
 * <p>LambdaUpdateWrapper 的 lambda 列名解析依赖 MyBatis-Plus TableInfo 缓存，
 * 纯单测环境需在 {@code @BeforeAll} 手动初始化。
 */
@DisplayName("ExamRecordService V16 暂存与记录复用")
class ExamRecordDraftTest {

    private final ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
    private final ExamQuestionMapper examQuestionMapper = mock(ExamQuestionMapper.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final HostMapper hostMapper = mock(HostMapper.class);
    private final PracticeService practiceService = mock(PracticeService.class);
    private final ExamRecordConvertMapper convertMapper = new ExamRecordConvertMapperImpl();
    private final ScoreAdjustLogMapper scoreAdjustLogMapper = mock(ScoreAdjustLogMapper.class);
    private final ExamGradeService examGradeService = mock(ExamGradeService.class);
    private final OrganizationMapper organizationMapper = mock(OrganizationMapper.class);

    private final ExamRecordServiceImpl service = new ExamRecordServiceImpl(
            examRecordMapper, examQuestionMapper, userMapper, hostMapper, practiceService,
            convertMapper, scoreAdjustLogMapper, examGradeService, organizationMapper);

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), ExamRecord.class);
    }

    private ExamRecord record(Long id, Long userId, String status, Long examAnswerId) {
        ExamRecord r = new ExamRecord();
        r.setId(id);
        r.setUserId(userId);
        r.setStatus(status);
        r.setExamAnswerId(examAnswerId);
        return r;
    }

    private FinishPracticeRequest request(List<String> screenshots, String output) {
        FinishPracticeRequest req = new FinishPracticeRequest();
        req.setScreenshots(screenshots);
        req.setCommandOutput(output);
        return req;
    }

    // ==================== saveDraft 校验链 ====================

    @Test
    @DisplayName("记录不存在 → NOT_FOUND")
    void saveDraft_recordNotFound() {
        when(examRecordMapper.selectById(1L)).thenReturn(null);
        assertThatThrownBy(() -> service.saveDraft(1L, 100L, request(null, null)))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ApiCode.NOT_FOUND))
                .hasMessage("练习记录不存在: 1");
        verify(examRecordMapper, never()).update(isNull(), any());
    }

    @Test
    @DisplayName("非本人操作 → FORBIDDEN")
    void saveDraft_notOwner_forbidden() {
        when(examRecordMapper.selectById(1L)).thenReturn(record(1L, 100L, "IN_PROGRESS", null));
        assertThatThrownBy(() -> service.saveDraft(1L, 200L, request(null, null)))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ApiCode.FORBIDDEN))
                .hasMessage("无权操作该练习记录");
        verify(examRecordMapper, never()).update(isNull(), any());
    }

    @Test
    @DisplayName("考试作答凭证 → VALIDATION_ERROR")
    void saveDraft_examAnswer_rejected() {
        when(examRecordMapper.selectById(1L)).thenReturn(record(1L, 100L, "IN_PROGRESS", 9L));
        assertThatThrownBy(() -> service.saveDraft(1L, 100L, request(null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("考试作答凭证不支持暂存");
        verify(examRecordMapper, never()).update(isNull(), any());
    }

    @Test
    @DisplayName("已提交（非 IN_PROGRESS）→ VALIDATION_ERROR")
    void saveDraft_alreadyFinished_rejected() {
        when(examRecordMapper.selectById(1L)).thenReturn(record(1L, 100L, "SUBMITTED", null));
        assertThatThrownBy(() -> service.saveDraft(1L, 100L, request(null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("练习已提交，不能暂存");
        verify(examRecordMapper, never()).update(isNull(), any());
    }

    // ==================== saveDraft 落库语义 ====================

    @Test
    @DisplayName("有效暂存：只 set 凭证两字段 + updatedAt，不动 status/endTime/durationSec/finishTime")
    void saveDraft_valid_updatesCredentialsOnly() {
        ExamRecord r = record(1L, 100L, "IN_PROGRESS", null);
        r.setStartTime(java.time.LocalDateTime.now().minusMinutes(10));
        when(examRecordMapper.selectById(1L)).thenReturn(r);

        ExamRecordDTO dto = service.saveDraft(1L, 100L,
                request(List.of("/uploads/a.png", "/uploads/b.png"), " ls -la "));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<ExamRecord>> cap =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(examRecordMapper).update(isNull(), cap.capture());
        LambdaUpdateWrapper<ExamRecord> wrapper = cap.getValue();

        String sqlSet = wrapper.getSqlSet();
        assertThat(sqlSet).contains("submit_screenshot").contains("submit_output")
                .contains("updated_at");
        assertThat(sqlSet)
                .doesNotContain("status")
                .doesNotContain("end_time")
                .doesNotContain("duration_sec")
                .doesNotContain("finish_time");

        Collection<Object> params = wrapper.getParamNameValuePairs().values();
        assertThat(params).contains("/uploads/a.png,/uploads/b.png", "ls -la");

        // DTO 回显凭证，状态/完成时间保持未完成态
        assertThat(dto.getSubmitScreenshot()).isEqualTo("/uploads/a.png,/uploads/b.png");
        assertThat(dto.getSubmitOutput()).isEqualTo("ls -la");
        assertThat(dto.getStatus()).isEqualTo("IN_PROGRESS");
        assertThat(dto.getFinishTime()).isNull();
        assertThat(dto.getEndTime()).isNull();
        assertThat(dto.getDurationSec()).isNull();
    }

    @Test
    @DisplayName("暂存空凭证 = 清空草稿：两个凭证字段均写空串")
    void saveDraft_empty_clearsDraft() {
        when(examRecordMapper.selectById(1L)).thenReturn(record(1L, 100L, "IN_PROGRESS", null));

        ExamRecordDTO dto = service.saveDraft(1L, 100L, request(null, null));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<ExamRecord>> cap =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(examRecordMapper).update(isNull(), cap.capture());
        Collection<Object> params = cap.getValue().getParamNameValuePairs().values();
        assertThat(Collections.frequency(params, "")).isEqualTo(2);
        assertThat(dto.getSubmitScreenshot()).isEmpty();
        assertThat(dto.getSubmitOutput()).isEmpty();
    }

    // ==================== saveDraft 凭证口径 ====================

    @Test
    @DisplayName("截图 URL 非 /uploads/ 开头 → VALIDATION_ERROR")
    void saveDraft_invalidUrlPrefix_rejected() {
        when(examRecordMapper.selectById(1L)).thenReturn(record(1L, 100L, "IN_PROGRESS", null));
        assertThatThrownBy(() -> service.saveDraft(1L, 100L,
                request(List.of("http://evil.com/a.png"), null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("截图 URL 必须以 /uploads/ 开头");
        verify(examRecordMapper, never()).update(isNull(), any());
    }

    @Test
    @DisplayName("截图超过 3 张 → VALIDATION_ERROR")
    void saveDraft_tooManyScreenshots_rejected() {
        when(examRecordMapper.selectById(1L)).thenReturn(record(1L, 100L, "IN_PROGRESS", null));
        assertThatThrownBy(() -> service.saveDraft(1L, 100L, request(List.of(
                "/uploads/1.png", "/uploads/2.png", "/uploads/3.png", "/uploads/4.png"), null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("截图最多 3 张");
        verify(examRecordMapper, never()).update(isNull(), any());
    }

    // ==================== startExam 复用未完成记录 ====================

    @Test
    @DisplayName("startExam：存在同用户/题目/主机的 IN_PROGRESS 记录 → 复用，不新建")
    void startExam_reusesInProgressRecord() {
        when(examQuestionMapper.selectById(5L)).thenReturn(new ExamQuestion());
        when(hostMapper.selectById(7L)).thenReturn(new Host());
        ExamRecord existing = record(99L, 100L, "IN_PROGRESS", null);
        existing.setQuestionId(5L);
        existing.setHostId(7L);
        existing.setSubmitScreenshot("/uploads/draft.png");
        existing.setSubmitOutput("whoami");
        // 复用查询与凭证补查两次 selectOne 均返回同一条已有记录
        when(examRecordMapper.selectOne(any())).thenReturn(existing);

        ExamRecordDTO dto = service.startExam(5L, 7L, 100L, null);

        verify(examRecordMapper, never()).insert(any(ExamRecord.class));
        assertThat(dto.getId()).isEqualTo(99L);
        assertThat(dto.getStatus()).isEqualTo("IN_PROGRESS");
        assertThat(dto.getSubmitScreenshot()).isEqualTo("/uploads/draft.png");
        assertThat(dto.getSubmitOutput()).isEqualTo("whoami");
    }

    @Test
    @DisplayName("startExam：无 IN_PROGRESS 记录 → 新建（原行为不变）")
    void startExam_createsNew_whenNoInProgress() {
        when(examQuestionMapper.selectById(5L)).thenReturn(new ExamQuestion());
        when(hostMapper.selectById(7L)).thenReturn(new Host());
        when(examRecordMapper.selectOne(any())).thenReturn(null);
        when(practiceService.findOrStartSession(100L, 7L)).thenReturn(3L);

        ExamRecordDTO dto = service.startExam(5L, 7L, 100L, null);

        ArgumentCaptor<ExamRecord> cap = ArgumentCaptor.forClass(ExamRecord.class);
        verify(examRecordMapper).insert(cap.capture());
        ExamRecord inserted = cap.getValue();
        assertThat(inserted.getQuestionId()).isEqualTo(5L);
        assertThat(inserted.getHostId()).isEqualTo(7L);
        assertThat(inserted.getUserId()).isEqualTo(100L);
        assertThat(inserted.getPracticeSessionId()).isEqualTo(3L);
        assertThat(inserted.getStatus()).isEqualTo("IN_PROGRESS");
        assertThat(dto.getStatus()).isEqualTo("IN_PROGRESS");
    }
}
