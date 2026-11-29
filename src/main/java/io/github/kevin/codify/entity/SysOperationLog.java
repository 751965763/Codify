package io.github.kevin.codify.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 系统操作日志实体，对应数据库表 {@code sys_operation_log}。
 *
 * <p>日志记录 write-once、永不修改，因此无 {@code updated_at} 字段。
 * 字段命名与 DDL 列名对齐（驼峰 ↔ 下划线，MyBatis-Plus 自动映射）。
 */
@Getter
@Setter
@TableName("sys_operation_log")
public class SysOperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("oper_user")
    private String operUser;

    @TableField("oper_path")
    private String operPath;

    @TableField("oper_type")
    private String operType;

    @TableField("oper_time")
    private LocalDateTime operTime;

    @TableField("oper_ip")
    private String operIp;

    @TableField("user_agent")
    private String userAgent;

    @TableField("request_method")
    private String requestMethod;

    @TableField("response_status")
    private Integer responseStatus;

    @TableField("duration_ms")
    private Integer durationMs;

    @TableField("oper_param")
    private String operParam;

    /** 业务执行前状态快照（脱敏后的短 JSON） */
    @TableField("before_state")
    private String beforeState;

    /** 业务执行后状态快照（脱敏后的短 JSON） */
    @TableField("after_state")
    private String afterState;

    /** 操作用户名（冗余存储，避免每次查询联表） */
    @TableField("username")
    private String username;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
