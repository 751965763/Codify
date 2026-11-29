package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 考试发布请求：POST /api/exams/{id}/publish。
 *
 * <p>组织为扁平单级，发布范围 = 组织多选集合；hostIds 为空表示不限定主机
 * （学生自选 + answered_hosts 留痕）。
 */
@Getter
@Setter
public class ExamPublishRequest {

    /** 发布到的组织 id 集合（必填，至少一个） */
    @NotEmpty(message = "发布组织不能为空（至少选择一个组织）")
    private List<@NotNull(message = "组织 ID 不能为空") Long> orgIds;

    /** 考试可用主机 id 集合（可空 = 学生自选主机并留痕） */
    private List<Long> hostIds;
}
