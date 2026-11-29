package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TranscriptSaveRequest {

    @Size(max = 400_000, message = "终端会话记录不能超过 400000 个字符")
    private String transcript;
}
