package io.github.kevin.codify.converter;

import org.mapstruct.MapperConfig;
import org.mapstruct.ReportingPolicy;

/**
 * 代码生成器与存量转换器的统一 MapStruct 约定。
 *
 * <p>目标属性漏映射直接编译失败；源属性允许多余字段。由框架或 Service 填充的
 * 目标属性必须在具体映射方法上通过 {@code @Mapping(ignore = true)} 显式声明。
 */
@MapperConfig(
        componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.ERROR,
        unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface BaseMapperConfig {
}
