package io.github.kevin.codify.mapper.projection;

import lombok.Getter;
import lombok.Setter;

public final class OrgUserCountProjection {

    private OrgUserCountProjection() {
    }

    @Getter
    @Setter
    public static class Row {
        private Long orgId;
        private Long cnt;
    }
}
