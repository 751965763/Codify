package io.github.kevin.shellforge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.shellforge.entity.SysOperationLog;
import io.github.kevin.shellforge.mapper.SysOperationLogMapper;
import io.github.kevin.shellforge.service.SysOperationLogService;
import io.github.kevin.shellforge.web.dto.LogClearRequest;
import io.github.kevin.shellforge.web.dto.SysOperationLogDTO;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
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

    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    @Transactional(readOnly = true)
    public IPage<SysOperationLogDTO> page(int page, int size, String username, String operType,
                                          String keyword, String startTime, String endTime) {
        QueryWrapper<SysOperationLog> wrapper = buildQueryWrapper(username, operType, keyword,
                startTime, endTime);
        wrapper.orderByDesc("oper_time");
        IPage<SysOperationLog> result = sysOperationLogMapper.selectPage(
                new Page<>(page, size), wrapper);
        return result.convert(this::toDTO);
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
    public void saveAsync(SysOperationLog opLog) {
        try {
            sysOperationLogMapper.insert(opLog);
        } catch (Exception e) {
            log.error("操作日志写入失败: operUser={}, operPath={}", opLog.getOperUser(), opLog.getOperPath(), e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<SysOperationLogDTO> exportAll(String username, String operType, String keyword,
                                               String startTime, String endTime) {
        QueryWrapper<SysOperationLog> wrapper = buildQueryWrapper(username, operType, keyword,
                startTime, endTime);
        wrapper.orderByDesc("oper_time");
        // 导出不含 oper_param 详情以减小体积
        wrapper.select(SysOperationLog.class, info -> !"oper_param".equals(info.getColumn()));
        List<SysOperationLog> list = sysOperationLogMapper.selectList(wrapper);
        return list.stream().map(this::toDTO).collect(Collectors.toList());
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
        dto.setCreatedAt(entity.getCreatedAt());
        return dto;
    }
}
