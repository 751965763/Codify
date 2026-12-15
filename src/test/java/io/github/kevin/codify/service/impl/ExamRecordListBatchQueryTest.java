package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.converter.ExamRecordConvertMapper;
import io.github.kevin.codify.entity.ExamRecord;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.mapper.ExamRecordMapper;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.mapper.OrganizationMapper;
import io.github.kevin.codify.mapper.ScoreAdjustLogMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.service.PracticeService;
import io.github.kevin.codify.service.internal.ExamGradeServiceInternal;
import io.github.kevin.codify.service.internal.HostServiceInternal;
import io.github.kevin.codify.web.dto.query.ExamRecordQuery;
import io.github.kevin.codify.web.dto.resp.ExamRecordDTO;
import io.github.kevin.codify.workspace.SnapshotService;
import io.github.kevin.codify.workspace.WorkspaceFileService;
import io.github.kevin.codify.workspace.WorkspaceService;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExamRecordListBatchQueryTest {

    private final ExamRecordMapper recordMapper = mock(ExamRecordMapper.class);
    private final ExamQuestionMapper questionMapper = mock(ExamQuestionMapper.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final HostMapper hostMapper = mock(HostMapper.class);
    private final OrganizationMapper organizationMapper = mock(OrganizationMapper.class);
    private final ExamRecordConvertMapper convertMapper = mock(ExamRecordConvertMapper.class);
    private final ExamRecordServiceImpl service = new ExamRecordServiceImpl(recordMapper,
            questionMapper, userMapper, hostMapper, mock(PracticeService.class), convertMapper,
            mock(ScoreAdjustLogMapper.class), mock(ExamGradeServiceInternal.class), organizationMapper,
            mock(WorkspaceService.class), mock(SnapshotService.class), mock(WorkspaceFileService.class),
            mock(HostServiceInternal.class));

    @Test
    void studentAndTeacherListsBatchSharedAssociationsRegardlessOfRowCount() {
        List<ExamRecord> records = new ArrayList<>();
        for (long id = 1; id <= 100; id++) {
            ExamRecord record = new ExamRecord();
            record.setId(id);
            record.setUserId(7L);
            record.setQuestionId(9L);
            record.setHostId(11L);
            records.add(record);
        }
        when(convertMapper.toDTO(any())).thenAnswer(invocation -> {
            ExamRecord record = invocation.getArgument(0);
            return new ExamRecordDTO();
        });
        when(recordMapper.selectPage(any(), any())).thenReturn(new Page<ExamRecord>(1, 100, 100)
                .setRecords(records));
        User user = new User();
        user.setId(7L);
        user.setOrgId(3L);
        when(userMapper.selectBatchIds(List.of(7L))).thenReturn(List.of(user));

        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("exam:record:listAll")).thenReturn(false);
            assertThat(service.page(7L, 1, 100).records()).hasSize(100);
            verify(questionMapper).selectBatchIds(List.of(9L));
            verify(userMapper).selectBatchIds(List.of(7L));
            verify(hostMapper).selectBatchIds(List.of(11L));

            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);
            ExamRecordQuery query = new ExamRecordQuery();
            query.setCurrent(1);
            query.setSize(100);
            assertThat(service.searchTeacher(query).records()).hasSize(100);
        }
        verify(questionMapper, org.mockito.Mockito.times(2)).selectBatchIds(any());
        verify(userMapper, org.mockito.Mockito.times(2)).selectBatchIds(any());
        verify(hostMapper, org.mockito.Mockito.times(2)).selectBatchIds(any());
        verify(organizationMapper).selectBatchIds(any());
        verify(userMapper, org.mockito.Mockito.never()).selectById(any());
    }

    @Test
    void emptyStudentAndTeacherPagesDoNotQueryAssociations() {
        when(recordMapper.selectPage(any(), any())).thenReturn(new Page<ExamRecord>(1, 20, 0));

        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("exam:record:listAll")).thenReturn(false);
            assertThat(service.page(7L, 1, 20).records()).isEmpty();

            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);
            ExamRecordQuery query = new ExamRecordQuery();
            query.setCurrent(1);
            query.setSize(20);
            assertThat(service.searchTeacher(query).records()).isEmpty();
        }

        verifyNoInteractions(questionMapper, userMapper, hostMapper, organizationMapper);
    }

    @Test
    void codePracticeWithoutHostOrUserOrganizationSkipsEmptyBatchQueries() {
        ExamRecord record = new ExamRecord();
        record.setId(1L);
        record.setUserId(7L);
        record.setQuestionId(9L);
        when(convertMapper.toDTO(any())).thenReturn(new ExamRecordDTO());
        when(recordMapper.selectPage(any(), any())).thenReturn(new Page<ExamRecord>(1, 20, 1)
                .setRecords(List.of(record)));
        User user = new User();
        user.setId(7L);
        when(userMapper.selectBatchIds(List.of(7L))).thenReturn(List.of(user));

        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);
            ExamRecordQuery query = new ExamRecordQuery();
            query.setCurrent(1);
            query.setSize(20);
            assertThat(service.searchTeacher(query).records()).hasSize(1);
        }

        verify(hostMapper, never()).selectBatchIds(any());
        verify(organizationMapper, never()).selectBatchIds(any());
    }
}
