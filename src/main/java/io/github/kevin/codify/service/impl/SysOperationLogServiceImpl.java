package io.github.kevin.codify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.codify.common.PageResult;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.entity.SysOperationLog;
import io.github.kevin.codify.mapper.SysOperationLogMapper;
import io.github.kevin.codify.service.SysOperationLogService;
import io.github.kevin.codify.web.dto.req.LogClearRequest;
import io.github.kevin.codify.web.dto.resp.SysOperationLogDTO;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 操作日志业务服务实现。
 *
 * <p>查询按 {@code oper_time} 降序；清理为物理删除（不可逆）；
 * 异步保存标注 {@code @Async("logExecutor")} 由专用线程池执行。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysOperationLogServiceImpl implements SysOperationLogService {

    private final SysOperationLogMapper sysOperationLogMapper;
    private final TransactionOperations transactionOperations;

    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    @Transactional(readOnly = true)
    public PageResult<SysOperationLogDTO> page(int page, int size, String username, String operType,
                                               String keyword, String startTime, String endTime) {
        QueryWrapper<SysOperationLog> wrapper = buildQueryWrapper(username, operType, keyword,
                startTime, endTime);
        wrapper.orderByDesc("oper_time");
        long pageCurrent = Math.max(1, page);
        long pageSize = Math.max(1, Math.min(size, 100));
        IPage<SysOperationLog> result = sysOperationLogMapper.selectPage(
                new Page<>(pageCurrent, pageSize), wrapper);
        return PageResult.of(result.convert(this::toDTO));
    }

    @Override
    @Transactional
    public int clear(LogClearRequest request) {
        if (request.getStartDate() == null || request.getEndDate() == null) {
            throw new IllegalArgumentException("startDate 和 endDate 均为必填");
        }
        QueryWrapper<SysOperationLog> wrapper = new QueryWrapper<>();
        wrapper.between("oper_time", request.getStartDate(), request.getEndDate());
        int count = Math.toIntExact(sysOperationLogMapper.selectCount(wrapper));
        if (count > 0) {
            sysOperationLogMapper.delete(wrapper);
        }
        return count;
    }

    @Override
    @Async("logExecutor")
    @Transactional
    public void saveAsync(SysOperationLogDTO opLog) {
        // @Async 线程不会继承调用方事务，写入必须由当前线程通过事务模板显式提交。
        // 不捕获持久化异常，交由异步异常处理器记录完整堆栈，避免静默丢失审计日志。
        transactionOperations.executeWithoutResult(status -> sysOperationLogMapper.insert(toEntity(opLog)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SysOperationLogDTO> exportAll(String username, String operType, String keyword,
                                               String startTime, String endTime) {
        QueryWrapper<SysOperationLog> wrapper = buildQueryWrapper(username, operType, keyword,
                startTime, endTime);
        wrapper.orderByDesc("oper_time");
        // 导出不读取请求参数与前后状态，避免大文本进入查询和响应体。
        wrapper.select(SysOperationLog.class, info -> !Set.of(
                "oper_param", "before_state", "after_state").contains(info.getColumn()));
        List<SysOperationLog> list = sysOperationLogMapper.selectList(wrapper);
        return list.stream().map(this::toExportDTO).collect(Collectors.toList());
    }

    /** 构建通用查询条件 */
    private QueryWrapper<SysOperationLog> buildQueryWrapper(String username, String operType,
                                                             String keyword, String startTime,
                                                             String endTime) {
        QueryWrapper<SysOperationLog> wrapper = new QueryWrapper<>();
        if (StringUtils.hasText(username)) {
            wrapper.like("username", username);
        }
        if (StringUtils.hasText(operType)) {
            wrapper.eq("oper_type", operType);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.like("oper_path", keyword);
        }
        if (StringUtils.hasText(startTime)) {
            wrapper.ge("oper_time", LocalDateTime.parse(startTime, DTF));
        }
        if (StringUtils.hasText(endTime)) {
            wrapper.le("oper_time", LocalDateTime.parse(endTime, DTF));
        }
        return wrapper;
    }

    /** DTO → 实体，仅用于持久化。 */
    private SysOperationLog toEntity(SysOperationLogDTO dto) {
        SysOperationLog entity = new SysOperationLog();
        entity.setId(dto.getId());
        entity.setOperUser(dto.getOperUser());
        entity.setUsername(dto.getUsername());
        entity.setOperPath(dto.getOperPath());
        entity.setOperType(dto.getOperType());
        entity.setOperTime(dto.getOperTime());
        entity.setOperIp(dto.getOperIp());
        entity.setUserAgent(dto.getUserAgent());
        entity.setRequestMethod(dto.getRequestMethod());
        entity.setResponseStatus(dto.getResponseStatus());
        entity.setDurationMs(dto.getDurationMs());
        entity.setOperParam(dto.getOperParam());
        entity.setBeforeState(dto.getBeforeState());
        entity.setAfterState(dto.getAfterState());
        entity.setCreatedAt(dto.getCreatedAt());
        return entity;
    }

    /** 实体 → DTO */
    private SysOperationLogDTO toDTO(SysOperationLog entity) {
        SysOperationLogDTO dto = new SysOperationLogDTO();
        dto.setId(entity.getId());
        dto.setOperUser(entity.getOperUser());
        dto.setUsername(entity.getUsername());
        dto.setOperPath(entity.getOperPath());
        dto.setOperType(entity.getOperType());
        dto.setOperTime(entity.getOperTime());
        dto.setOperIp(entity.getOperIp());
        dto.setUserAgent(entity.getUserAgent());
        dto.setRequestMethod(entity.getRequestMethod());
        dto.setResponseStatus(entity.getResponseStatus());
        dto.setDurationMs(entity.getDurationMs());
        dto.setOperParam(entity.getOperParam());
        dto.setBeforeState(entity.getBeforeState());
        dto.setAfterState(entity.getAfterState());
        dto.setCreatedAt(entity.getCreatedAt());
        return dto;
    }

    /** 实体 → 导出 DTO，显式丢弃大文本字段，避免异常数据源绕过查询列裁剪。 */
    private SysOperationLogDTO toExportDTO(SysOperationLog entity) {
        SysOperationLogDTO dto = toDTO(entity);
        dto.setOperParam(null);
        dto.setBeforeState(null);
        dto.setAfterState(null);
        return dto;
    }
}
