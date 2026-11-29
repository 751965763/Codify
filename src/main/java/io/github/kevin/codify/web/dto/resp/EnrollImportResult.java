package io.github.kevin.codify.web.dto.resp;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 名单导入结果（FR-01-03 批量导入反馈）。 */
@Getter
@Setter
public class EnrollImportResult {

    /** 成功选课人数。 */
    private int imported;

    /** 未找到的用户名。 */
    private List<String> notFound;

    /** 已存在选课关系被跳过的用户名。 */
    private List<String> skipped;
}
