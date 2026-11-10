package io.github.kevin.shellforge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.web.dto.ExamDTO;
import io.github.kevin.shellforge.web.dto.ExamPublishRequest;
import io.github.kevin.shellforge.web.dto.ExamQuestionRefItemRequest;
import io.github.kevin.shellforge.web.dto.ExamSaveRequest;
import io.github.kevin.shellforge.web.vo.ExamVO;
import java.util.List;

/**
 * 上机考试（试卷）业务服务接口。
 *
 * <p>教师端：试卷 CRUD、组卷（含题目快照与总分重算）、发布（组织多选 + 主机范围）、
 * 撤回、成绩列表；学生端：本人组织已发布考试列表（状态机 + session 摘要）。
 */
public interface ExamService {

    /** 创建试卷（DRAFT）。 */
    ExamDTO create(ExamSaveRequest request);

    /** 更新试卷基本信息（名称/说明/时间窗口/时长）。 */
    ExamDTO update(Long id, ExamSaveRequest request);

    /** 删除试卷（仅 DRAFT 可删）。 */
    void delete(Long id);

    /** 试卷详情（含题目引用、发布组织与主机范围）。 */
    ExamDTO getById(Long id);

    /** 教师端试卷分页。 */
    IPage<ExamDTO> page(String keyword, String status, long current, long size);

    /**
     * 保存试卷题目（全量覆盖）：生成题目快照并重算 total_score（仅 DRAFT 可操作）。
     *
     * @param examId 试卷 ID
     * @param items  卷面题目列表（questionId + sortNo + score）
     */
    ExamDTO saveQuestions(Long examId, List<ExamQuestionRefItemRequest> items);

    /**
     * 发布考试：写 exam_org / exam_host，status=PUBLISHED（DRAFT/WITHDRAWN 可发布）。
     *
     * <p>hostIds 为空 = 不限定主机（学生自选 + 留痕）。
     */
    ExamDTO publish(Long id, ExamPublishRequest request);

    /** 撤回考试：PUBLISHED → WITHDRAWN。 */
    ExamDTO withdraw(Long id);

    /** 学生端：本人组织已发布的考试列表（状态机 + 本人 session 摘要）。 */
    List<ExamVO> listForStudent();
}
