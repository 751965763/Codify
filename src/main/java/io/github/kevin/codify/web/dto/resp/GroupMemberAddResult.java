package io.github.kevin.codify.web.dto.resp;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 批量添加小组成员结果。
 *
 * <p>部分成功语义：已在其他小组、未选课的用户不写入，按原因分别回传，
 * 前端据此提示，避免整批失败。
 */
@Getter
@Setter
public class GroupMemberAddResult {

    /** 本次实际加入的成员数。 */
    private int added;

    /** 已属于本课程其他小组、被跳过的用户ID。 */
    private List<Long> alreadyGrouped = List.of();

    /** 未选该课程、被拒绝的用户ID。 */
    private List<Long> notEnrolled = List.of();
}
