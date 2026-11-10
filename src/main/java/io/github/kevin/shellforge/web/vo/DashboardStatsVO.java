package io.github.kevin.shellforge.web.vo;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 首页看板统计视图对象。
 *
 * <p>各 count 来自对应 Mapper 的 {@code selectCount(null)}；{@code rankTop} 为练习排行榜前 5 名。
 */
@Getter
@Setter
public class DashboardStatsVO {

    /** 主机总数 */
    private Long hostTotal;

    /** 练习会话总数（全量统计，不分状态） */
    private Long practiceSessionTotal;

    /** 练习排行榜前 5 名 */
    private List<RankVO> rankTop;

    /** 学习卡片数 */
    private Long learningCardTotal;

    /** 组织数 */
    private Long organizationTotal;
}
