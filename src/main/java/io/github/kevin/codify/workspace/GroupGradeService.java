package io.github.kevin.codify.workspace;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.CodeSubmission;
import io.github.kevin.codify.entity.EduAssignment;
import io.github.kevin.codify.entity.EduGroup;
import io.github.kevin.codify.entity.EduGroupGrade;
import io.github.kevin.codify.entity.EduGroupGradeMember;
import io.github.kevin.codify.mapper.CodeSubmissionMapper;
import io.github.kevin.codify.mapper.EduGroupGradeMapper;
import io.github.kevin.codify.mapper.EduGroupGradeMemberMapper;
import io.github.kevin.codify.mapper.EduGroupMapper;
import io.github.kevin.codify.mapper.projection.GroupGradeProjection.GroupGradeMemberRow;
import io.github.kevin.codify.mapper.projection.GroupGradeProjection.GroupGradeRow;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.GroupGradeDTO;
import io.github.kevin.codify.web.dto.resp.GroupGradeMemberDTO;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * G3 小组评分：一次评分只作用于该作业下「已提交」的组内成员。
 *
 * <p>口径：组内已提交成员同分；未提交成员不写入、不得分；
 * 个人单独评分（score_source=INDIVIDUAL）不会被小组评分覆盖；调组或补交不改写已评快照。</p>
 */
@Service
@RequiredArgsConstructor
public class GroupGradeService {

    /** 分数来源：小组统一分。 */
    public static final String SCORE_SOURCE_GROUP = "GROUP";
    /** 分数来源：个人评分覆盖小组分。 */
    public static final String SCORE_SOURCE_INDIVIDUAL = "INDIVIDUAL";

    private final EduGroupGradeMapper gradeMapper;
    private final EduGroupGradeMemberMapper gradeMemberMapper;
    private final EduGroupMapper groupMapper;
    private final CodeSubmissionMapper submissionMapper;
    private final AssignmentService assignmentService;
    private final CourseService courseService;

    /** 作业下的小组评分视图（含未评分小组）。 */
    @Transactional(readOnly = true)
    public List<GroupGradeDTO> list(Long assignmentId) {
        EduAssignment assignment = assignmentService.get(assignmentId);
        courseService.assertCourseManageable(assignment.getCourseId());
        return assemble(assignmentId, assignment.getCourseId());
    }

    /** 小组统一评分：写小组分、固化成员快照，并把分数刷到已提交成员的最新提交。 */
    @Transactional
    public GroupGradeDTO save(Long assignmentId,
                              Long groupId,
                              Integer score,
                              String comment,
                              Long graderId) {
        EduAssignment assignment = assignmentService.get(assignmentId);
        Long courseId = assignment.getCourseId();
        courseService.assertCourseManageable(courseId);
        if (score == null || score < 0 || score > 100) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "成绩范围 0-100");
        }
        EduGroup group = groupMapper.selectById(groupId);
        if (group == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "小组不存在");
        }
        if (!courseId.equals(group.getCourseId())) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "小组不属于该课程");
        }
        if (group.getStatus() != null && group.getStatus() == 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "小组已归档，不能评分");
        }

        LocalDateTime now = LocalDateTime.now();
        EduGroupGrade grade = gradeMapper.selectOne(new QueryWrapper<EduGroupGrade>()
                .eq("assignment_id", assignmentId)
                .eq("group_id", groupId));
        if (grade == null) {
            grade = new EduGroupGrade();
            grade.setAssignmentId(assignmentId);
            grade.setGroupId(groupId);
            grade.setScore(score);
            grade.setComment(comment);
            grade.setGradedBy(graderId);
            grade.setGradedAt(now);
            gradeMapper.insert(grade);
        } else {
            grade.setScore(score);
            grade.setComment(comment);
            grade.setGradedBy(graderId);
            grade.setGradedAt(now);
            gradeMapper.updateById(grade);
        }

        // 成员快照：仅记录已提交成员；个人评分成员保留个人分，不参与覆盖
        List<GroupGradeMemberRow> rows = gradeMapper
                .selectMemberRows(assignmentId, courseId).stream()
                .filter(row -> groupId.equals(row.groupId()))
                .toList();
        gradeMemberMapper.delete(new QueryWrapper<EduGroupGradeMember>()
                .eq("group_grade_id", grade.getId()));
        for (GroupGradeMemberRow row : rows) {
            if (row.submissionId() == null) {
                continue;
            }
            EduGroupGradeMember member = new EduGroupGradeMember();
            member.setGroupGradeId(grade.getId());
            member.setUserId(row.userId());
            member.setSubmissionId(row.submissionId());
            gradeMemberMapper.insert(member);

            if (SCORE_SOURCE_INDIVIDUAL.equals(row.scoreSource())) {
                continue;
            }
            submissionMapper.update(null, new UpdateWrapper<CodeSubmission>()
                    .eq("id", row.submissionId())
                    .set("score", score)
                    .set("comment", comment)
                    .set("score_source", SCORE_SOURCE_GROUP)
                    .set("graded_by", graderId)
                    .set("graded_at", now));
        }

        return assemble(assignmentId, courseId).stream()
                .filter(dto -> groupId.equals(dto.groupId()))
                .findFirst()
                .orElse(new GroupGradeDTO(groupId, group.getName(), 0, 0,
                        grade.getScore(), grade.getComment(), grade.getGradedAt(), List.of()));
    }

    private List<GroupGradeDTO> assemble(Long assignmentId, Long courseId) {
        List<GroupGradeRow> groups = gradeMapper.selectGradeRows(assignmentId, courseId);
        Map<Long, List<GroupGradeMemberRow>> memberMap = gradeMapper
                .selectMemberRows(assignmentId, courseId).stream()
                .collect(Collectors.groupingBy(GroupGradeMemberRow::groupId));
        List<GroupGradeDTO> result = new ArrayList<>(groups.size());
        for (GroupGradeRow row : groups) {
            List<GroupGradeMemberRow> members = memberMap.getOrDefault(row.groupId(), List.of());
            List<GroupGradeMemberDTO> memberDtos = members.stream()
                    .map(m -> new GroupGradeMemberDTO(m.userId(), m.username(), m.nickname(),
                            m.submissionId(), m.attemptNo(), m.score(), m.scoreSource(),
                            m.submittedAt()))
                    .toList();
            int submitted = (int) members.stream().filter(m -> m.submissionId() != null).count();
            result.add(new GroupGradeDTO(row.groupId(), row.groupName(), members.size(),
                    submitted, row.score(), row.comment(), row.gradedAt(), memberDtos));
        }
        return result;
    }
}
