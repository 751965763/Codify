package io.github.kevin.codify.web.dto.resp;

import io.github.kevin.codify.web.dto.resp.ExamQuestionRefDTO;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 考试（试卷）数据传输对象。
 *
 * <p>教师端列表/详情共用；详情含题目引用列表、发布组织与主机范围。
 */
@Getter
@Setter
public class ExamDTO {

    private Long id;
    private String name;
    private String description;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    /** 考试时长（分钟） */
    private Integer durationMin;
    /** DRAFT / PUBLISHED / WITHDRAWN */
    private String status;
    /** 试卷总分（保存题目时重算） */
    private Integer totalScore;
    private Boolean allowReconnect;
    private Long createdBy;
    /** 创建人用户名（回填） */
    private String createdByName;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** 发布组织 id 集合 */
    private List<Long> orgIds;
    /** 发布组织名称集合（回填，与 orgIds 同序） */
    private List<String> orgNames;
    /** 考试可用主机 id 集合 */
    private List<Long> hostIds;
    /** 试卷题目列表（按 sortNo 升序） */
    private List<ExamQuestionRefDTO> questionRefs;
}
