package io.github.kevin.shellforge.web.vo;

import lombok.Getter;
import lombok.Setter;

/**
 * 练习排行榜视图对象。
 *
 * <p>username / nickname 可能为空，由 service 层根据用户表补全。
 */
@Getter
@Setter
public class RankVO {

    /** 用户 id */
    private Long userId;

    /** 用户名（聚合查询默认不返回，由 service 补全） */
    private String username;

    /** 用户昵称（聚合查询默认不返回，由 service 补全；前端优先展示昵称） */
    private String nickname;

    /** 计入排名的已评分练习记录数（V13：由 exam_record 聚合） */
    private Long sessionCount;

    /** 真实得分总分（V13：SUM(COALESCE(manual_score, score))，教师改分生效） */
    private Long totalScore;

    /** 排名（按总分降序，并列名次相同，采用稠密排名） */
    private Integer rank;
}
