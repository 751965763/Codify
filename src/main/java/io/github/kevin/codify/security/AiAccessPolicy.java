package io.github.kevin.codify.security;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.ExamRecord;
import io.github.kevin.codify.service.UserService;
import io.github.kevin.codify.web.dto.resp.UserDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * AI 业务的 Service 级身份与数据范围策略。
 *
 * <p>超管放行；学生仅本人记录；教师必须同时具备对应权限、teacher 角色和有效组织。
 * 身份、角色、权限或用户归属解析失败均拒绝，不使用空用户 ID 查询代替鉴权。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiAccessPolicy {

    private static final String SUPER_ADMIN = "super-admin";
    private static final String STUDENT = "student";
    private static final String TEACHER = "teacher";

    private final UserService userService;

    /** 已鉴权操作者；组织仅对教师有效。 */
    public record Operator(long userId, Long orgId, boolean student, boolean superAdmin) {
    }

    public Operator authorize(String permission) {
        final long userId;
        try {
            if (!StpUtil.isLogin()) {
                throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
            }
            userId = StpUtil.getLoginIdAsLong();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("AI 操作身份解析失败，拒绝访问");
            throw new BusinessException(ApiCode.UNAUTHORIZED, "身份解析失败，拒绝访问");
        }

        final boolean superAdmin;
        try {
            superAdmin = StpUtil.hasRole(SUPER_ADMIN);
        } catch (Exception e) {
            log.warn("AI 操作角色解析失败，拒绝访问: operator={}", userId);
            throw new BusinessException(ApiCode.FORBIDDEN, "权限解析失败，拒绝访问");
        }
        if (superAdmin) {
            return new Operator(userId, null, false, true);
        }

        final boolean student;
        final boolean teacher;
        final boolean permitted;
        try {
            student = StpUtil.hasRole(STUDENT);
            teacher = StpUtil.hasRole(TEACHER);
            permitted = StpUtil.hasPermission(permission);
        } catch (Exception e) {
            log.warn("AI 操作角色或权限解析失败，拒绝访问: operator={}", userId);
            throw new BusinessException(ApiCode.FORBIDDEN, "权限解析失败，拒绝访问");
        }
        if (!permitted) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权执行该 AI 操作");
        }
        if (student) {
            return new Operator(userId, null, true, false);
        }
        if (!teacher) {
            throw new BusinessException(ApiCode.FORBIDDEN, "仅教师或超级管理员可执行该 AI 操作");
        }

        UserDTO operator = findUser(userId);
        if (operator == null || !Long.valueOf(userId).equals(operator.getId()) || operator.getOrgId() == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "教师组织信息缺失，拒绝访问");
        }
        return new Operator(userId, operator.getOrgId(), false, false);
    }

    /** 教师操作仅允许超管或具备有效组织的教师执行。 */
    public Operator authorizeTeacher(String permission) {
        Operator operator = authorize(permission);
        if (operator.student()) {
            throw new BusinessException(ApiCode.FORBIDDEN, "学生无权执行教师操作");
        }
        return operator;
    }

    /** 全局配置仅允许超管或具备有效组织的教师管理。 */
    public Operator authorizeConfig(String permission) {
        return authorizeTeacher(permission);
    }

    /** 校验记录归属；远程调用前后必须分别执行。 */
    public void assertRecordAccess(Operator operator, ExamRecord record) {
        if (record == null || record.getId() == null || record.getUserId() == null) {
            throw new BusinessException(ApiCode.FORBIDDEN, "练习记录缺少归属信息，拒绝访问");
        }
        if (operator.superAdmin()) {
            return;
        }
        if (operator.student()) {
            if (!Long.valueOf(operator.userId()).equals(record.getUserId())) {
                throw new BusinessException(ApiCode.FORBIDDEN, "无权访问其他学生的练习记录");
            }
            return;
        }
        if ("REVOKED".equals(record.getStatus())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "该练习记录已被学生撤回");
        }
        UserDTO owner = findUser(record.getUserId());
        if (owner == null || !record.getUserId().equals(owner.getId())
                || owner.getOrgId() == null || !owner.getOrgId().equals(operator.orgId())) {
            log.warn("AI 练习记录跨组织访问被拒绝: recordId={}, operator={}",
                    record.getId(), operator.userId());
            throw new BusinessException(ApiCode.FORBIDDEN, "无权访问其他组织学生的记录");
        }
    }

    private UserDTO findUser(Long userId) {
        if (userId == null) {
            return null;
        }
        try {
            return userService.getUserDTOById(userId);
        } catch (Exception e) {
            log.warn("AI 用户归属解析失败，拒绝访问: userId={}", userId);
            return null;
        }
    }
}
