package io.github.kevin.codify;

import io.github.kevin.codify.converter.ChapterConvertMapper;
import io.github.kevin.codify.converter.ExamRecordConvertMapper;
import io.github.kevin.codify.converter.LearningCardConvertMapper;
import io.github.kevin.codify.entity.Chapter;
import io.github.kevin.codify.entity.ExamRecord;
import io.github.kevin.codify.entity.LearningCard;
import io.github.kevin.codify.web.dto.req.ChapterCreateRequest;
import io.github.kevin.codify.web.dto.resp.ChapterDTO;
import io.github.kevin.codify.web.dto.req.ChapterUpdateRequest;
import io.github.kevin.codify.web.dto.resp.ExamRecordDTO;
import io.github.kevin.codify.web.dto.req.LearningCardCreateRequest;
import io.github.kevin.codify.web.dto.resp.LearningCardDTO;
import io.github.kevin.codify.web.dto.req.LearningCardUpdateRequest;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 第二批 CRUD 优化 MapStruct 转换器纯单元测试（无 Spring 上下文，离线可跑）。
 *
 * <p>覆盖本批新增/修改的 3 个转换器：
 * <ul>
 *   <li>{@link ChapterConvertMapper}</li>
 *   <li>{@link LearningCardConvertMapper}</li>
 *   <li>{@link ExamRecordConvertMapper}</li>
 * </ul>
 *
 * <p>验证重点：
 * <ul>
 *   <li>创建请求 → 实体时，id / 审计字段 / createdBy 等由框架或 Service 处理的字段被 {@code ignore}（保持 null）；</li>
 *   <li>{@code applyUpdate} 的 {@code NullValuePropertyMappingStrategy=IGNORE} 保证部分更新不覆盖实体原值；</li>
 *   <li>实体 → DTO 时，enrichment 字段（章节名 / 学习状态 / 关联知识点 / 用户与主机信息等）被 {@code ignore}（保持 null），留给 Service 层回填；</li>
 *   <li>请求/实体独有、DTO 中不存在的关联字段（如 {@code knowledgePointIds}、{@code aiScore}）通过 {@code unmappedSourcePolicy=IGNORE} 整体忽略、不报异常。</li>
 * </ul>
 */
class MapStructConversionTestBatch2 {

    private final ChapterConvertMapper chapterMapper = Mappers.getMapper(ChapterConvertMapper.class);
    private final LearningCardConvertMapper cardMapper = Mappers.getMapper(LearningCardConvertMapper.class);
    private final ExamRecordConvertMapper examRecordMapper = Mappers.getMapper(ExamRecordConvertMapper.class);

    // ==================== ChapterConvertMapper ====================

    @Test
    void chapter_toEntity_ignoresIdAndAuditFields() {
        ChapterCreateRequest req = new ChapterCreateRequest();
        req.setName("第 1 章");
        req.setDescription("入门");
        req.setSort(3);
        req.setStatus(1);

        Chapter chapter = chapterMapper.toEntity(req);

        assertEquals("第 1 章", chapter.getName());
        assertEquals("入门", chapter.getDescription());
        assertEquals(3, chapter.getSort());
        assertEquals(1, chapter.getStatus());
        assertNull(chapter.getId(), "id 应被 ignore");
        assertNull(chapter.getCreatedBy(), "createdBy 应被 ignore");
        assertNull(chapter.getCreatedAt(), "createdAt 应被 ignore");
        assertNull(chapter.getUpdatedAt(), "updatedAt 应被 ignore");
    }

    @Test
    void chapter_toDTO_mapsEntityDerivedFields() {
        Chapter chapter = new Chapter();
        chapter.setId(11L);
        chapter.setName("第 1 章");
        chapter.setDescription("入门");
        chapter.setSort(3);
        chapter.setStatus(1);
        chapter.setCreatedBy(7L);

        ChapterDTO dto = chapterMapper.toDTO(chapter);

        assertEquals(11L, dto.getId());
        assertEquals("第 1 章", dto.getName());
        assertEquals("入门", dto.getDescription());
        assertEquals(3, dto.getSort());
        assertEquals(1, dto.getStatus());
        assertEquals(7L, dto.getCreatedBy());
    }

    @Test
    void chapter_applyUpdate_overridesNonNullAndKeepsOriginalForNullSource() {
        Chapter chapter = new Chapter();
        chapter.setName("旧");
        chapter.setDescription("旧描述");
        chapter.setSort(2);
        chapter.setStatus(0);
        chapter.setId(99L);
        chapter.setCreatedBy(5L);
        chapter.setUpdatedAt(LocalDateTime.now());

        ChapterUpdateRequest req = new ChapterUpdateRequest();
        req.setName("新"); // 仅更新 name，其余为 null

        chapterMapper.applyUpdate(req, chapter);

        assertEquals("新", chapter.getName(), "非 null 字段应被覆盖");
        assertEquals("旧描述", chapter.getDescription(), "null 源字段不应覆盖原值");
        assertEquals(2, chapter.getSort(), "null 源字段不应覆盖原值");
        assertEquals(0, chapter.getStatus(), "null 源字段不应覆盖原值");
        assertEquals(99L, chapter.getId(), "id 被显式 ignore，应保持原值");
        assertEquals(5L, chapter.getCreatedBy(), "createdBy 被显式 ignore，应保持原值");
    }

    // ==================== LearningCardConvertMapper ====================

    @Test
    void learningCard_toEntity_mapsBaseFieldsAndIgnoresEntityOnly() {
        LearningCardCreateRequest req = new LearningCardCreateRequest();
        req.setTitle("如何配置 SSH");
        req.setContent("步骤一...");
        req.setDifficulty("EASY");
        req.setTags("linux,ssh");
        req.setChapterId(4L);
        req.setRequiredDurationSec(120);
        req.setKnowledgePointIds(List.of(1L, 2L)); // 关联字段由 Service 单独维护

        LearningCard card = cardMapper.toEntity(req);

        assertEquals("如何配置 SSH", card.getTitle());
        assertEquals("步骤一...", card.getContent());
        assertEquals("EASY", card.getDifficulty());
        assertEquals("linux,ssh", card.getTags());
        assertEquals(4L, card.getChapterId());
        assertEquals(120, card.getRequiredDurationSec());
        // knowledgePointIds 在请求中但实体无对应字段 → unmappedSourcePolicy=IGNORE，不报错
        assertNull(card.getId(), "id 应被 ignore");
        assertEquals(1, card.getStatus(), "status 应保留实体默认值，转换器不得从请求覆盖");
        assertNull(card.getCreatedBy(), "createdBy 由 Service 注入，应被 ignore");
        assertNull(card.getCreatedAt(), "createdAt 应被 ignore");
        assertNull(card.getUpdatedAt(), "updatedAt 应被 ignore");
    }

    @Test
    void learningCard_toDTO_mapsEntityDerivedAndIgnoresEnrichment() {
        LearningCard card = new LearningCard();
        card.setId(21L);
        card.setTitle("如何配置 SSH");
        card.setContent("步骤一...");
        card.setDifficulty("EASY");
        card.setTags("linux,ssh");
        card.setStatus(1);
        card.setChapterId(4L);
        card.setRequiredDurationSec(120);
        card.setCreatedBy(8L);
        card.setCreatedAt(LocalDateTime.now());
        card.setUpdatedAt(LocalDateTime.now());

        LearningCardDTO dto = cardMapper.toDTO(card);

        assertEquals(21L, dto.getId());
        assertEquals("如何配置 SSH", dto.getTitle());
        assertEquals("步骤一...", dto.getContent());
        assertEquals("EASY", dto.getDifficulty());
        assertEquals("linux,ssh", dto.getTags());
        assertEquals(1, dto.getStatus());
        assertEquals(4L, dto.getChapterId());
        assertEquals(120, dto.getRequiredDurationSec());
        assertEquals(8L, dto.getCreatedBy());
        // enrichment 字段由 Service 补充，转换层必须保持 null
        assertNull(dto.getChapterName(), "chapterName 由 Service 回填，应被 ignore（null）");
        assertNull(dto.getLearningStatus(), "learningStatus 由 Service 回填，应被 ignore（null）");
        assertNull(dto.getAccumulatedDurationSec(), "accumulatedDurationSec 由 Service 回填，应被 ignore（null）");
        assertNull(dto.getKnowledgePointIds(), "knowledgePointIds 由 Service 回填，应被 ignore（null）");
        assertNull(dto.getKnowledgePointNames(), "knowledgePointNames 由 Service 回填，应被 ignore（null）");
    }

    @Test
    void learningCard_applyUpdate_overridesNonNullAndKeepsOriginalForNullSource() {
        LearningCard card = new LearningCard();
        card.setTitle("旧标题");
        card.setContent("旧内容");
        card.setDifficulty("EASY");
        card.setTags("old");
        card.setChapterId(4L);
        card.setRequiredDurationSec(120);
        card.setStatus(1);
        card.setId(99L);
        card.setCreatedBy(5L);
        card.setUpdatedAt(LocalDateTime.now());

        LearningCardUpdateRequest req = new LearningCardUpdateRequest();
        req.setTitle("新标题"); // 仅更新 title，其余为 null

        cardMapper.applyUpdate(req, card);

        assertEquals("新标题", card.getTitle(), "非 null 字段应被覆盖");
        assertEquals("旧内容", card.getContent(), "null 源字段不应覆盖原值");
        assertEquals("EASY", card.getDifficulty(), "null 源字段不应覆盖原值");
        assertEquals("old", card.getTags(), "null 源字段不应覆盖原值");
        assertEquals(4L, card.getChapterId(), "null 源字段不应覆盖原值");
        assertEquals(120, card.getRequiredDurationSec(), "null 源字段不应覆盖原值");
        assertEquals(1, card.getStatus(), "status 不在请求中，应保持原值");
        assertEquals(99L, card.getId(), "id 被显式 ignore，应保持原值");
        assertEquals(5L, card.getCreatedBy(), "createdBy 被显式 ignore，应保持原值");
    }

    // ==================== ExamRecordConvertMapper ====================

    @Test
    void examRecord_toDTO_mapsEntityDerivedAndIgnoresEnrichment() {
        ExamRecord record = new ExamRecord();
        record.setId(31L);
        record.setQuestionId(5L);
        record.setUserId(6L);
        record.setHostId(7L);
        record.setPracticeSessionId(8L);
        record.setStartTime(LocalDateTime.now().minusMinutes(10));
        record.setEndTime(LocalDateTime.now());
        record.setDurationSec(600);
        record.setScore(85);
        record.setManualScore(92);
        record.setScoreDetail("{\"passed\":true}");
        record.setStatus("DONE");
        record.setCreatedAt(LocalDateTime.now().minusMinutes(10));
        record.setUpdatedAt(LocalDateTime.now());
        // aiScore / aiScoreDetail 为 V7 新增实体独有字段，DTO 无对应 → unmappedSourcePolicy=IGNORE
        record.setAiScore(90);
        record.setAiScoreDetail("{\"score\":90}");

        ExamRecordDTO dto = examRecordMapper.toDTO(record);

        assertEquals(31L, dto.getId());
        assertEquals(5L, dto.getQuestionId());
        assertEquals(6L, dto.getUserId());
        assertEquals(7L, dto.getHostId());
        assertEquals(8L, dto.getPracticeSessionId());
        assertEquals(600, dto.getDurationSec());
        assertEquals(85, dto.getScore());
        assertEquals(92, dto.getManualScore());
        assertEquals("{\"passed\":true}", dto.getScoreDetail());
        assertEquals("DONE", dto.getStatus());
        // enrichment 字段由 Service 关联查询或按业务规则补充，转换层必须保持 null
        assertNull(dto.getQuestionTitle(), "questionTitle 由 Service 回填，应被 ignore（null）");
        assertNull(dto.getQuestionName(), "questionName 由 Service 回填，应被 ignore（null）");
        assertNull(dto.getUsername(), "username 由 Service 回填，应被 ignore（null）");
        assertNull(dto.getUserRealName(), "userRealName 由 Service 回填，应被 ignore（null）");
        assertNull(dto.getOrgName(), "orgName 由 Service 回填，应被 ignore（null）");
        assertNull(dto.getHostName(), "hostName 由 Service 回填，应被 ignore（null）");
        assertNull(dto.getHostIp(), "hostIp 由 Service 回填，应被 ignore（null）");
        assertNull(dto.getDisplayScore(), "displayScore 由 Service 按改分口径计算，应被 ignore（null）");
    }
}
