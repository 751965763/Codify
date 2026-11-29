package io.github.kevin.codify.web.dto.resp;

import java.util.List;

/**
 * 批量导入结果。
 *
 * @param imported       成功创建的用户数
 * @param skipped        跳过/失败的行数
 * @param errors         逐行失败原因（最多返回前 50 条）
 * @param defaultPassword 成功用户的统一初始密码
 */
public record UserImportResult(int imported, int skipped, List<String> errors, String defaultPassword) {
}
