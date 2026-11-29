package io.github.kevin.codify.web.dto.req;

/**
 * 批量导入用户的单行数据（用户名 / 昵称 / 所属组织名称）。
 *
 * <p>前端从 CSV 或 Excel 粘贴内容解析后提交；组织按名称精确匹配
 * {@code organization.name}，不存在时该行导入失败。
 */
public record UserImportRow(String username, String nickname, String orgName) {
}
