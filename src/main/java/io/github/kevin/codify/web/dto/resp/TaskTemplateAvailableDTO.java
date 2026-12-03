package io.github.kevin.codify.web.dto.resp;

/** 工作区下拉可选的启用模板活动（作业 / 上机题）。 */
public record TaskTemplateAvailableDTO(String ownerType, Long ownerId, String label, String entryPath) {
}
