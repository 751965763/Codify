package io.github.kevin.codify.mapper.projection;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RankRecordPO {

    private Long recordId;
    private String questionTitle;
    private String hostName;
    private String hostIp;
    private LocalDateTime startTime;
    private Integer durationSec;
    private Integer score;
    private Integer manualScore;
    private Integer displayScore;
    private String status;
}
