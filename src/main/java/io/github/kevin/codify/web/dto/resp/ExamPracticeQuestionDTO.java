package io.github.kevin.codify.web.dto.resp;

/**
 * 练习页可见的题目内容（学生端）。
 *
 * <p>刻意不含 {@code referenceAnswer} 与 {@code objectiveContent}（后者含 correctKeys），
 * 供「题目内容抽屉」在编程工作台内展示任务要求，登录即可读取。
 */
public record ExamPracticeQuestionDTO(
        Long id,
        String title,
        String name,
        String questionType,
        String difficulty,
        Integer score,
        Integer suggestedDuration,
        String chapterName) {
}
