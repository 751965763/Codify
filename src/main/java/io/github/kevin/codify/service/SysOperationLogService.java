package io.github.kevin.codify.service;

import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.web.dto.req.LogClearRequest;
import io.github.kevin.codify.web.dto.resp.SysOperationLogDTO;
import java.util.List;

/**
 * 操作日志业务服务接口。
 *
 * <p>写入与查询均以 DTO 为边界，持久化实体由实现内部转换。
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
    PageResult<SysOperationLogDTO> page(int page, int size, String username, String operType,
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
     * @param opLog 操作日志 DTO
     */
    void saveAsync(SysOperationLogDTO opLog);

    /**
     * 导出全量操作日志（不含 oper_param、before_state、after_state 大文本字段）。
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
