package io.github.kevin.codify.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 小组成员（V22，G1）。
 *
 * <p>{@code course_id} 为冗余列，用于支撑「同一课程内一人一组」的唯一约束；
 * 写入方必须保证与小组所属课程一致。
 */
@Getter
@Setter
@TableName("edu_group_member")
public class EduGroupMember {

    public static final String ROLE_LEADER = "LEADER";
    public static final String ROLE_MEMBER = "MEMBER";

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("group_id")
    private Long groupId;

    @TableField("course_id")
    private Long courseId;

    @TableField("user_id")
    private Long userId;

    @TableField("member_role")
    private String memberRole = ROLE_MEMBER;

    @TableField("joined_at")
    private LocalDateTime joinedAt;
}
