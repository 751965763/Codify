package io.github.kevin.codify.service;

import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.web.vo.ExamChapterVO;
import io.github.kevin.codify.web.dto.req.ExamQuestionCreateRequest;
import io.github.kevin.codify.web.dto.resp.ExamQuestionDTO;
import io.github.kevin.codify.web.dto.req.ExamQuestionUpdateRequest;
import java.util.List;

/**
 * 上机题目业务服务接口。
 */
public interface ExamQuestionService {

    /**
     * 分页查询题目（支持关键字/难度/上线状态/章节/题目类型筛选）。
     *
     * @param keyword      标题模糊搜索（LIKE）
     * @param difficulty   难度精确过滤（EASY/MEDIUM/HARD，可空）
     * @param isOnline     上线状态过滤（可空=不过滤）
     * @param chapterId    章节ID过滤（可空=不过滤）
     * @param questionType 题目类型过滤（HANDS_ON/OBJECTIVE，可空=不过滤，V11 新增）
     * @param current      当前页码
     * @param size         每页条数
     * @return 分页结果
     */
    PageResult<ExamQuestionDTO> page(String keyword, String difficulty, Boolean isOnline,
                                Long chapterId, String questionType, long current, long size);

    /** 查询已上线题目列表（isOnline=1）。 */
    List<ExamQuestionDTO> listOnline();

    /**
     * 按章节分组查询已上线题目，含每章解锁状态（需求2）。
     *
     * <p>解锁规则：第1章恒解锁；第N章解锁⟺第N-1章有上线题目且全部已完成(已提交或已批阅)。
     * 未关联章节的题目归入"未分类"组（恒解锁）。
     *
     * @return 章节分组列表（按sort升序，未分类组在最后）
     */
    List<ExamChapterVO> listOnlineByChapter();

    /** 查询单条题目详情 */
    ExamQuestionDTO getById(Long id);

    /**
     * V17 练习页题目视图（登录即可读）：仅下发任务要求与元信息，
     * 不含 {@code referenceAnswer} 与客观题选项，供编程工作台内的「题目内容」抽屉使用。
     */
    io.github.kevin.codify.web.dto.resp.ExamPracticeQuestionDTO practiceView(Long id);

    /** 创建题目 */
    ExamQuestionDTO create(ExamQuestionCreateRequest request);

    /** 更新题目（部分字段可空） */
    ExamQuestionDTO update(Long id, ExamQuestionUpdateRequest request);

    /** 删除题目 */
    void delete(Long id);

    /** 上线题目（set isOnline=1） */
    void online(Long id);

    /** 下线题目（set isOnline=0） */
    void offline(Long id);
}
