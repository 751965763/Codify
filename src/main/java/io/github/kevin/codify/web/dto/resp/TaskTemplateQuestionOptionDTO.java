package io.github.kevin.codify.web.dto.resp;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * 教师为「上机题」配置代码模板时的题目下拉选项。
 *
 * <p>只暴露 id / 名称 / 要求摘要，不含参考答案与客观题选项；
 * 用课程模板管理权限保护，避免教师因缺少 exam:question:list 而无法选题。
 */
@Getter
@Setter
@AllArgsConstructor
public class TaskTemplateQuestionOptionDTO {

    private Long id;
    private String name;
    private String title;
}
