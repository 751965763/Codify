package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.converter.ExamRecordConvertMapper;
import io.github.kevin.codify.entity.ExamRecord;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.mapper.ExamRecordMapper;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.mapper.OrganizationMapper;
import io.github.kevin.codify.mapper.ScoreAdjustLogMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.internal.ExamGradeServiceInternal;
import io.github.kevin.codify.service.internal.HostServiceInternal;
import io.github.kevin.codify.service.PracticeService;
import io.github.kevin.codify.web.dto.query.ExamRecordQuery;
import io.github.kevin.codify.workspace.SnapshotService;
import io.github.kevin.codify.workspace.WorkspaceFileService;
import io.github.kevin.codify.workspace.WorkspaceService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class ExamRecordAuthorizationTest {

    private final ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final ExamRecordServiceImpl service = new ExamRecordServiceImpl(
            examRecordMapper, mock(ExamQuestionMapper.class), userMapper, mock(HostMapper.class),
            mock(PracticeService.class), mock(ExamRecordConvertMapper.class),
            mock(ScoreAdjustLogMapper.class), mock(ExamGradeServiceInternal.class), mock(OrganizationMapper.class),
            mock(WorkspaceService.class), mock(SnapshotService.class), mock(WorkspaceFileService.class),
            mock(HostServiceInternal.class));

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), ExamRecord.class);
    }

    @Test
    @DisplayName("getById 与其他详情入口一致执行组织数据范围校验")
    void getById_rejectsCrossOrganizationAccess() {
        ExamRecord record = new ExamRecord();
        record.setId(1L);
        record.setUserId(100L);
        when(examRecordMapper.selectById(1L)).thenReturn(record);
        when(userMapper.selectById(100L)).thenReturn(user(100L, 1L));
        when(userMapper.selectById(200L)).thenReturn(user(200L, 2L));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(200L);

            assertThatThrownBy(() -> service.getById(1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权访问");
        }
    }

    @Test
    @DisplayName("同组织学生无批阅权限时不能回看他人提交代码")
    void replay_rejectsSameOrganizationWithoutReviewPermission() {
        ExamRecord record = new ExamRecord();
        record.setId(1L);
        record.setUserId(100L);
        record.setStatus("SUBMITTED");
        when(examRecordMapper.selectById(1L)).thenReturn(record);
        when(userMapper.selectById(100L)).thenReturn(user(100L, 1L));
        when(userMapper.selectById(200L)).thenReturn(user(200L, 1L));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(false);
            stp.when(() -> StpUtil.hasPermission("exam:paper:review")).thenReturn(false);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(200L);

            assertThatThrownBy(() -> service.listPracticeCodeFiles(1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权访问其他学生");
        }
    }

    @Test
    @DisplayName("同组织教师具备批阅权限时可回看提交代码")
    void replay_allowsSameOrganizationReviewer() {
        ExamRecord record = new ExamRecord();
        record.setId(1L);
        record.setUserId(100L);
        record.setStatus("SUBMITTED");
        when(examRecordMapper.selectById(1L)).thenReturn(record);
        when(userMapper.selectById(100L)).thenReturn(user(100L, 1L));
        when(userMapper.selectById(200L)).thenReturn(user(200L, 1L));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(200L);

            org.assertj.core.api.Assertions.assertThat(service.listPracticeCodeFiles(1L)).isEmpty();
        }
    }

    @Test
    @DisplayName("终端记录投影包含状态，已撤回内容对教师不可读")
    void transcript_rejectsRevokedRecordForReviewer() {
        ExamRecord record = new ExamRecord();
        record.setId(1L);
        record.setUserId(100L);
        record.setStatus("REVOKED");
        record.setTranscript("private transcript");
        when(examRecordMapper.selectOne(any())).thenReturn(record);
        when(userMapper.selectById(100L)).thenReturn(user(100L, 1L));
        when(userMapper.selectById(200L)).thenReturn(user(200L, 1L));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(200L);

            assertThatThrownBy(() -> service.getTranscript(1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("撤回");
        }
        var captor = org.mockito.ArgumentCaptor.forClass(
                com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper.class);
        verify(examRecordMapper).selectOne(captor.capture());
        assertThat(captor.getValue().getSqlSelect())
                .contains("status", "transcript", "user_id");
    }

    @Test
    @DisplayName("记录缺少用户归属时拒绝访问，不再 fail-open")
    void getById_rejectsMissingOwner() {
        ExamRecord record = new ExamRecord();
        record.setId(1L);
        when(examRecordMapper.selectById(1L)).thenReturn(record);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);

            assertThatThrownBy(() -> service.getById(1L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("缺少归属信息");
        }
    }

    @Test
    @DisplayName("学生即使持有列表权限也不能调用教师多维查询")
    void teacherSearch_rejectsStudentBeforeQuery() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("student")).thenReturn(true);
            stp.when(() -> StpUtil.hasPermission("exam:record:list")).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(200L);

            assertThatThrownBy(() -> service.searchTeacher(new ExamRecordQuery()))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权查询教师练习记录");
            verifyNoInteractions(examRecordMapper, userMapper);
        }
    }

    @Test
    @DisplayName("无组织教师执行多维查询时拒绝且不查询记录")
    void teacherSearch_rejectsMissingOrganizationBeforeQuery() {
        when(userMapper.selectById(200L)).thenReturn(user(200L, null));
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("student")).thenReturn(false);
            stp.when(() -> StpUtil.hasPermission("exam:record:list")).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(200L);

            assertThat(service.searchTeacher(new ExamRecordQuery()).records()).isEmpty();
            verifyNoInteractions(examRecordMapper);
        }
    }

    private User user(Long id, Long orgId) {
        User user = new User();
        user.setId(id);
        user.setOrgId(orgId);
        return user;
    }
}
