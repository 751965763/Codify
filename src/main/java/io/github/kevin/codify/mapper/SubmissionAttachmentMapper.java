package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.SubmissionAttachment;
import io.github.kevin.codify.mapper.projection.SubmissionAttachmentCount;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/** 作业提交附件 Mapper（V23）。 */
public interface SubmissionAttachmentMapper extends BaseMapper<SubmissionAttachment> {

    /** 某作业下各提交的附件数量（只统计已绑定的附件）。 */
    List<SubmissionAttachmentCount> countByAssignment(@Param("assignmentId") Long assignmentId);
}
