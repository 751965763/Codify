package io.github.kevin.codify.mapper.projection;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

public final class ExamStatisticsProjection {

    private ExamStatisticsProjection() {
    }

    @Getter
    @Setter
    public static class GroupRow {
        private String id;
        private String name;
        private Long cnt;
    }

    @Getter
    @Setter
    public static class DetailRow {
        private Long id;
        private Long questionId;
        private String questionTitle;
        private String questionName;
        private Long userId;
        private String username;
        private String userRealName;
        private String orgName;
        private Long hostId;
        private String hostName;
        private String hostIp;
        private Long practiceSessionId;
        private Long workspaceId;
        private Long snapshotId;
        private LocalDateTime revokeTime;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private LocalDateTime finishTime;
        private String submitScreenshot;
        private String submitOutput;
        private Integer durationSec;
        private Integer score;
        private Integer manualScore;
        private String adjustComment;
        private Long examAnswerId;
        private Integer displayScore;
        private String scoreDetail;
        private String status;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }
}
