package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 批量导入选课名单请求（FR-01-03）。 */
@Getter
@Setter
public class EnrollImportRequest {

    /** 目标班级；可空（仅选课不编班）。 */
    private Long classId;

    /** 学生用户名列表（一行一个，对应 user.username）。 */
    @Size(max = 500, message = "单次最多导入 500 名学生")
    private List<String> usernames;
}
