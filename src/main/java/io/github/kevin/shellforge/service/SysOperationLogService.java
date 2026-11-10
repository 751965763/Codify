package io.github.kevin.shellforge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.entity.SysOperationLog;
import io.github.kevin.shellforge.web.dto.LogClearRequest;
import io.github.kevin.shellforge.web.dto.SysOperationLogDTO;
import java.util.List;

/**
 * 操作日志业务服务接口。
 */
public interface SysOperationLogService {

    /**
     * 分页查询操作日志。
     *
     * @param page     当前页
     * @param size     每页条数
     * @param username 操作人用户名（模糊匹配）
     * @param operType 操作类型过滤
     * @param keyword  关键词（匹配 oper_path）
     * @param startTime 操作时间起
     * @param endTime   操作时间止
     * @return 分页结果
     */
    IPage<SysOperationLogDTO> page(int page, int size, String username, String operType,
                                   String keyword, String startTime, String endTime);

    /**
     * 按时间范围批量清理操作日志。
     *
     * @param request 包含 startDate / endDate
     * @return 被删除的记录条数
     */
    int clear(LogClearRequest request);

    /**
     * 异步保存操作日志（fire-and-forget）。
     *
     * @param log 操作日志��体
     */
    void saveAsync(SysOperationLog opLog);

    /**
     * 导出全量操作日志（不含 oper_param 详情）。
     *
     * @param username  操作人用户名过滤
     * @param operType  操作类型过滤
     * @param keyword   关键词过滤
     * @param startTime 操作时间起
     * @param endTime   操作时间止
     * @return 日志 DTO 列表
     */
    List<SysOperationLogDTO> exportAll(String username, String operType, String keyword,
                                       String startTime, String endTime);
}
