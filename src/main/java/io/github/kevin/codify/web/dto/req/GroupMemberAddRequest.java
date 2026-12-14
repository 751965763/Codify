package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 批量添加小组成员请求。 */
@Getter
@Setter
public class GroupMemberAddRequest {

    @NotEmpty(message = "请选择要添加的学生")
    @Size(max = 200, message = "单次最多添加 200 名学生")
    private List<Long> userIds;
}
