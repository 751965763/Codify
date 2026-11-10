package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.service.PracticeService;
import io.github.kevin.shellforge.web.vo.RankRecordVO;
import io.github.kevin.shellforge.web.vo.RankVO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 排行榜控制器（模块三）。
 *
 * <p>{@code /api/rank} 返回按用户真实得分（exam_record）降序的排名（含并列名次与用户名）；
 * {@code /api/rank/{userId}/sessions} 返回该用户的已评分练习记录明细（与主榜同源）。
 * 两者均需 {@code rank:list} 权限。
 */
@RestController
@RequestMapping("/api/rank")
@RequiredArgsConstructor
public class RankController {

    private final PracticeService practiceService;

    @SaCheckPermission("rank:list")
    @GetMapping
    public R<List<RankVO>> rank() {
        return R.ok(practiceService.rankList());
    }

    @SaCheckPermission("rank:list")
    @GetMapping("/{userId}/sessions")
    public R<List<RankRecordVO>> sessions(@PathVariable Long userId) {
        return R.ok(practiceService.listRankRecords(userId));
    }
}
