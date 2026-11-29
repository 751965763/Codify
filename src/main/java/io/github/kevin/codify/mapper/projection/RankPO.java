package io.github.kevin.codify.mapper.projection;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RankPO {

    private Long userId;
    private String username;
    private String nickname;
    private Long sessionCount;
    private Long totalScore;
    private Integer rank;
}
