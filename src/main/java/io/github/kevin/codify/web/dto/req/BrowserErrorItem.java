package io.github.kevin.codify.web.dto.req;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Browser error item accepted by the reporting endpoint. */
@Getter
@Setter
public class BrowserErrorItem {
    private String filePath;
    private Integer lineNumber;
    private String level;
    private String message;
    private String type;
    private LocalDateTime capturedAt;
}
