package io.github.kevin.codify.mapper.projection;

import java.time.LocalDateTime;
import java.util.List;

public record LearningCardDetailProjection(Long id, String title, String content, String difficulty,
                                            String tags, String bgColor, Integer status, Long chapterId,
                                            Integer requiredDurationSec, Long createdBy,
                                            LocalDateTime createdAt, LocalDateTime updatedAt,
                                            String chapterName, String learningStatus,
                                            Integer accumulatedDurationSec,
                                            List<CardKnowledgeProjection> knowledgePoints) {
}
