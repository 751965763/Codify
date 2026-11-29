package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.entity.ExamQuestion;
import io.github.kevin.codify.entity.ExamRecord;
import io.github.kevin.codify.entity.SysAiConfig;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.mapper.ExamRecordMapper;
import io.github.kevin.codify.mapper.PracticeCommandMapper;
import io.github.kevin.codify.mapper.PracticeSessionMapper;
import io.github.kevin.codify.mapper.SysAiConfigMapper;
import io.github.kevin.codify.security.AiAccessPolicy;
import io.github.kevin.codify.security.CryptoService;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.web.dto.resp.AiGradeResultDTO;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

@DisplayName("AI 评分数据范围、失败关闭与并发回写")
class AiGradeAuthorizationTest {

    private final ExamRecordMapper recordMapper = mock(ExamRecordMapper.class);
    private final ExamQuestionMapper questionMapper = mock(ExamQuestionMapper.class);
    private final PracticeCommandMapper commandMapper = mock(PracticeCommandMapper.class);
    private final PracticeSessionMapper sessionMapper = mock(PracticeSessionMapper.class);
    private final SysAiConfigMapper configMapper = mock(SysAiConfigMapper.class);
    private final CryptoService cryptoService = mock(CryptoService.class);
    private final UserService userService = mock(UserService.class);
    private final AiAccessPolicy accessPolicy = new AiAccessPolicy(userService);
    private final AiGradeTransactionService transactionService = new AiGradeTransactionService(
            recordMapper, questionMapper, commandMapper, sessionMapper, configMapper, accessPolicy);
    private final AiGradeServiceImpl service = new AiGradeServiceImpl(transactionService, cryptoService);

    @Test
    @DisplayName("教师不能读取或回写其他组织学生的练习记录")
    void teacherCannotGradeCrossOrganizationRecord() {
        stubRecord(100L);
        when(userService.getUserDTOById(100L)).thenReturn(user(100L, 1L));
        when(userService.getUserDTOById(200L)).thenReturn(user(200L, 2L));
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            teacher(stp, true);

            AiGradeResultDTO result = service.gradeByAI(1L);

            assertThat(result.getComment()).contains("无权");
            verifyNoInteractions(questionMapper, commandMapper, sessionMapper, configMapper,
                    cryptoService);
        }
    }

    @Test
    @DisplayName("教师缺少 AI 评分权限时在读取记录前拒绝")
    void teacherWithoutPermissionDeniedBeforeRecordLookup() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            teacher(stp, false);

            AiGradeResultDTO result = service.gradeByAI(1L);

            assertThat(result.getComment()).contains("无权");
            verifyNoInteractions(recordMapper, questionMapper, commandMapper, sessionMapper,
                    configMapper, cryptoService, userService);
        }
    }

    @Test
    @DisplayName("学生只能 AI 评分本人记录")
    void studentCannotGradeAnotherStudentsRecord() {
        stubRecord(100L);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            student(stp, 200L, true);

            AiGradeResultDTO result = service.gradeByAI(1L);

            assertThat(result.getComment()).contains("无权");
            verifyNoInteractions(questionMapper, commandMapper, sessionMapper, configMapper,
                    cryptoService);
        }
    }

    @Test
    @DisplayName("登录身份解析失败时拒绝且不查询记录")
    void identityResolutionFailureDeniesBeforeRecordLookup() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenThrow(new IllegalStateException("bad session"));

            AiGradeResultDTO result = service.gradeByAI(1L);

            assertThat(result.getComment()).contains("身份");
            verifyNoInteractions(recordMapper, questionMapper, commandMapper, sessionMapper,
                    configMapper, cryptoService, userService);
        }
    }

    @Test
    @DisplayName("教师无组织时失败关闭，不用空组织查询记录")
    void teacherWithoutOrganizationDeniedBeforeRecordLookup() {
        when(userService.getUserDTOById(200L)).thenReturn(user(200L, null));
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            teacher(stp, true);

            AiGradeResultDTO result = service.gradeByAI(1L);

            assertThat(result.getComment()).contains("组织");
            verifyNoInteractions(recordMapper, questionMapper, commandMapper, sessionMapper, configMapper);
        }
    }

    @Test
    @DisplayName("同组织教师可评分，学生本人可评分")
    void authorizedTeacherAndOwnerCanGrade() {
        stubRecord(100L);
        stubPromptData();
        when(userService.getUserDTOById(100L)).thenReturn(user(100L, 1L));
        when(userService.getUserDTOById(200L)).thenReturn(user(200L, 1L));
        when(recordMapper.selectOne(any())).thenReturn(record(100L));
        when(recordMapper.updateById(any(ExamRecord.class))).thenReturn(1);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class);
             MockedConstruction<RestTemplate> http = mockConstruction(RestTemplate.class,
                     (client, context) -> when(client.postForEntity(anyString(), any(), any()))
                             .thenReturn(ResponseEntity.ok(aiResponse())))) {
            teacher(stp, true);
            assertThat(service.gradeByAI(1L).getScore()).isEqualTo(88);

            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("student")).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(100L);
            assertThat(service.gradeByAI(1L).getScore()).isEqualTo(88);
        }
        verify(recordMapper, org.mockito.Mockito.times(2)).updateById(any(ExamRecord.class));
    }

    @Test
    @DisplayName("HTTP 返回期间记录被并发修改时拒绝回写")
    void concurrentRecordChangePreventsWriteBack() {
        stubRecord(100L);
        stubPromptData();
        when(userService.getUserDTOById(100L)).thenReturn(user(100L, 1L));
        when(userService.getUserDTOById(200L)).thenReturn(user(200L, 1L));
        ExamRecord changed = record(100L);
        changed.setStatus("GRADED");
        changed.setUpdatedAt(LocalDateTime.now().plusSeconds(5));
        when(recordMapper.selectOne(any())).thenReturn(changed);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class);
             MockedConstruction<RestTemplate> http = mockConstruction(RestTemplate.class,
                     (client, context) -> when(client.postForEntity(anyString(), any(), any()))
                             .thenReturn(ResponseEntity.ok(aiResponse())))) {
            teacher(stp, true);

            AiGradeResultDTO result = service.gradeByAI(1L);

            assertThat(result.getComment()).contains("已变更");
            verify(recordMapper, never()).updateById(any(ExamRecord.class));
        }
    }

    @Test
    @DisplayName("超管可跨组织评分，但仍要求记录归属完整")
    void superAdminCanGradeButMissingOwnerIsRejected() {
        ExamRecord record = stubRecord(100L);
        stubPromptData();
        when(recordMapper.selectOne(any())).thenReturn(record);
        when(recordMapper.updateById(any(ExamRecord.class))).thenReturn(1);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class);
             MockedConstruction<RestTemplate> http = mockConstruction(RestTemplate.class,
                     (client, context) -> when(client.postForEntity(anyString(), any(), any()))
                             .thenReturn(ResponseEntity.ok(aiResponse())))) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(900L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);
            assertThat(service.gradeByAI(1L).getScore()).isEqualTo(88);

            stp.verify(() -> StpUtil.hasPermission("ai:grade"), never());
            record.setUserId(null);
            assertThat(service.gradeByAI(1L).getComment()).contains("归属");
        }
        verifyNoInteractions(userService);
    }

    private void teacher(MockedStatic<StpUtil> stp, boolean permitted) {
        stp.when(StpUtil::isLogin).thenReturn(true);
        stp.when(StpUtil::getLoginIdAsLong).thenReturn(200L);
        stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
        stp.when(() -> StpUtil.hasRole("student")).thenReturn(false);
        stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(true);
        stp.when(() -> StpUtil.hasPermission("ai:grade")).thenReturn(permitted);
    }

    private void student(MockedStatic<StpUtil> stp, long userId, boolean permitted) {
        stp.when(StpUtil::isLogin).thenReturn(true);
        stp.when(StpUtil::getLoginIdAsLong).thenReturn(userId);
        stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
        stp.when(() -> StpUtil.hasRole("student")).thenReturn(true);
        stp.when(() -> StpUtil.hasPermission("ai:grade")).thenReturn(permitted);
    }

    private ExamRecord stubRecord(Long ownerId) {
        ExamRecord record = record(ownerId);
        when(recordMapper.selectById(1L)).thenReturn(record);
        return record;
    }

    private ExamRecord record(Long ownerId) {
        ExamRecord record = new ExamRecord();
        record.setId(1L);
        record.setUserId(ownerId);
        record.setQuestionId(10L);
        record.setStatus("SUBMITTED");
        record.setUpdatedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
        return record;
    }

    private void stubPromptData() {
        ExamQuestion question = new ExamQuestion();
        question.setId(10L);
        question.setTitle("test");
        question.setReferenceAnswer("ls");
        question.setScore(100);
        when(questionMapper.selectById(10L)).thenReturn(question);
        when(commandMapper.selectList(any())).thenReturn(List.of());
        SysAiConfig config = new SysAiConfig();
        config.setId(1L);
        config.setBaseUrl("https://example.invalid");
        config.setModelName("test-model");
        config.setApiKeyEnc("encrypted");
        when(configMapper.selectById(1L)).thenReturn(config);
        when(cryptoService.decrypt("encrypted")).thenReturn("test-key");
    }

    private UserDTO user(Long id, Long orgId) {
        UserDTO user = new UserDTO();
        user.setId(id);
        user.setOrgId(orgId);
        return user;
    }

    private String aiResponse() {
        return """
                {"choices":[{"message":{"content":"{\\"score\\":88,\\"maxScore\\":100,\\"comment\\":\\"ok\\",\\"deductions\\":[]}"}}]}
                """;
    }
}
