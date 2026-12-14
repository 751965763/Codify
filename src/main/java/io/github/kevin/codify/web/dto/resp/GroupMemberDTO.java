package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 小组成员视图对象。 */
@Getter
@Setter
public class GroupMemberDTO {

    private Long userId;

    private String username;

    private String nickname;

    /** LEADER 组长 / MEMBER 组员。 */
    private String memberRole;

    private Long classId;

    private String className;

    private LocalDateTime joinedAt;
}
