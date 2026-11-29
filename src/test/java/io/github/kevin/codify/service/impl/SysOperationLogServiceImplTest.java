package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.entity.SysOperationLog;
import io.github.kevin.codify.mapper.SysOperationLogMapper;
import io.github.kevin.codify.web.dto.resp.SysOperationLogDTO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.util.List;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionOperations;

@DisplayName("异步操作日志事务边界")
class SysOperationLogServiceImplTest {

    private final SysOperationLogMapper mapper = mock(SysOperationLogMapper.class);
    private final TransactionOperations transactionOperations = mock(TransactionOperations.class);
    private final SysOperationLogServiceImpl service =
            new SysOperationLogServiceImpl(mapper, transactionOperations);

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysOperationLog.class);
    }

    @Test
    @DisplayName("异步写入在事务模板内执行并持久化前后状态字段")
    void saveAsyncExecutesInsertInsideTransaction() {
        SysOperationLogDTO opLog = new SysOperationLogDTO();
        opLog.setOperUser("7");
        opLog.setUsername("student");
        opLog.setOperPath("/api/workspace/../secret");
        opLog.setOperType("SECURITY");
        opLog.setOperIp("127.0.0.1");
        opLog.setRequestMethod("GET");
        opLog.setResponseStatus(403);
        opLog.setOperParam("{\"path\":\"/api/workspace/../secret\"}");
        opLog.setBeforeState("{\"status\":\"ACTIVE\",\"password\":\"***\"}");
        opLog.setAfterState("{\"status\":\"REVOKED\",\"password\":\"***\"}");
        opLog.setDurationMs(0);
        doAnswer(invocation -> {
            invocation.<java.util.function.Consumer<TransactionStatus>>getArgument(0)
                    .accept(mock(TransactionStatus.class));
            return null;
        }).when(transactionOperations).executeWithoutResult(any());

        service.saveAsync(opLog);

        verify(transactionOperations).executeWithoutResult(any());
        ArgumentCaptor<SysOperationLog> entityCaptor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(mapper).insert(entityCaptor.capture());
        assertThat(entityCaptor.getValue()).usingRecursiveComparison().isEqualTo(opLog);
    }

    @Test
    @DisplayName("持久化异常不被吞掉")
    void saveAsyncPropagatesPersistenceFailure() {
        SysOperationLogDTO opLog = new SysOperationLogDTO();
        opLog.setOperUser("7");
        opLog.setUsername("student");
        opLog.setOperPath("/api/workspace/../secret");
        opLog.setOperType("SECURITY");
        opLog.setOperIp("127.0.0.1");
        opLog.setRequestMethod("GET");
        opLog.setResponseStatus(403);
        opLog.setOperParam("path traversal rejected");
        opLog.setDurationMs(0);
        IllegalStateException failure = new IllegalStateException("insert failed");
        doAnswer(invocation -> {
            invocation.<java.util.function.Consumer<TransactionStatus>>getArgument(0)
                    .accept(mock(TransactionStatus.class));
            return null;
        }).when(transactionOperations).executeWithoutResult(any());
        doThrow(failure).when(mapper).insert(any(SysOperationLog.class));

        assertThatThrownBy(() -> service.saveAsync(opLog)).isSameAs(failure);
    }

    @Test
    @DisplayName("分页查询把实体前后状态完整映射到 DTO")
    void pageMapsStateFieldsToDto() {
        SysOperationLog entity = new SysOperationLog();
        entity.setId(11L);
        entity.setBeforeState("{\"status\":\"OLD\"}");
        entity.setAfterState("{\"status\":\"NEW\"}");
        Page<SysOperationLog> page = new Page<>(1, 20, 1);
        page.setRecords(List.of(entity));
        when(mapper.selectPage(any(), any())).thenReturn(page);

        PageResult<SysOperationLogDTO> result = service.page(1, 20, null, null, null, null, null);

        assertThat(result.records()).singleElement().satisfies(dto -> {
            assertThat(dto.getBeforeState()).isEqualTo("{\"status\":\"OLD\"}");
            assertThat(dto.getAfterState()).isEqualTo("{\"status\":\"NEW\"}");
        });
    }

    @Test
    @DisplayName("导出查询和响应均排除请求参数与前后状态大文本")
    void exportExcludesLargeAuditTextFields() throws Exception {
        SysOperationLog entity = new SysOperationLog();
        entity.setId(9L);
        entity.setOperUser("7");
        entity.setUsername("student");
        entity.setOperPath("主机管理");
        entity.setOperType("UPDATE");
        entity.setOperParam("{\"password\":\"***\"}");
        entity.setBeforeState("{\"status\":\"OLD\"}");
        entity.setAfterState("{\"status\":\"NEW\"}");
        when(mapper.selectList(any())).thenReturn(List.of(entity));

        List<SysOperationLogDTO> exported = service.exportAll(null, null, null, null, null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<SysOperationLog>> wrapperCaptor =
                ArgumentCaptor.forClass(QueryWrapper.class);
        verify(mapper).selectList(wrapperCaptor.capture());
        assertThat(wrapperCaptor.getValue().getSqlSelect())
                .doesNotContain("oper_param", "before_state", "after_state");
        assertThat(exported).singleElement().satisfies(dto -> {
            assertThat(dto.getOperParam()).isNull();
            assertThat(dto.getBeforeState()).isNull();
            assertThat(dto.getAfterState()).isNull();
        });
        String json = new ObjectMapper().writeValueAsString(exported.getFirst());
        assertThat(json).doesNotContain("operParam", "beforeState", "afterState");
    }
}
