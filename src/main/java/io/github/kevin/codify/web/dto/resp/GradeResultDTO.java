package io.github.kevin.codify.web.dto.resp;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 评分结果 DTO。
 */
@Getter
@Setter
public class GradeResultDTO {

    /** 练习记录 ID */
    private Long recordId;

    /** 得分 */
    private Integer score;

    /** 满分（题目分值） */
    private Integer totalScore;

    /** 匹配命令数 */
    private Integer matched;

    /** 期望命令总数 */
    private Integer total;

    /** 匹配率（0.0 ~ 1.0） */
    private Double rate;

    /** 评分状态：GRADED */
    private String status;

    /** 匹配明细 */
    private List<MatchDetail> details;

    /**
     * 单条命令匹配明细。
     */
    @Getter
    @Setter
    public static class MatchDetail {

        /** 期望命令 */
        private String expected;

        /** 实际命令 */
        private String actual;

        /** 是否匹配 */
        private Boolean match;
    }

    /**
     * 客观题自动判分结果（V11 内部使用）。
     */
    @Getter
    @Setter
    public static class ObjectiveGrade {

        /** 得分（全对得满分，否则 0 分） */
        private Integer score;

        /** 判分明细 JSON（correct/selectedKeys/correctKeys） */
        private String detail;
    }
}
