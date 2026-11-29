package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 上机练习记录数据传输对象，用于列表与详情展示。
 */
@Getter
@Setter
public class ExamRecordDTO {

    private Long id;
    private Long questionId;
    private String questionTitle;
    private String questionName;
    private Long userId;
    private String username;
    /** 回填：用户昵称（真实姓名） */
    private String userRealName;
    /** 回填：所属组织名称 */
    private String orgName;
    private Long hostId;
    private String hostName;
    private String hostIp;
    private Long practiceSessionId;
    /** V17 新增：代码练习所在工作区ID（SSH 练习为 null） */
    private Long workspaceId;
    /** V17 新增：提交代码生成的快照ID（未提交代码为 null） */
    private Long snapshotId;
    /** V17 新增：撤回时间（status=REVOKED 时有值） */
    private LocalDateTime revokeTime;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    /** V14 新增：完成练习时间（未完成为 null） */
    private LocalDateTime finishTime;
    /** V16 新增：提交/暂存的截图凭证 CSV（逗号分隔，批阅/回填用） */
    private String submitScreenshot;
    /** V16 新增：提交/暂存的命令行结果（终端会话全文，批阅/回填用） */
    private String submitOutput;
    private Integer durationSec;
    private Integer score;
    /** V11 新增：教师改分后的最终得分（NULL=未人工干预） */
    private Integer manualScore;
    /** V11 新增：最近一次改分批注 */
    private String adjustComment;
    /** V11 新增：考试作答行ID（非考试练习为 NULL） */
    private Long examAnswerId;
    /** V11 新增：展示分 = COALESCE(manual_score, score) */
    private Integer displayScore;
    private String scoreDetail;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
