package io.github.kevin.codify.arch;

import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import io.github.kevin.codify.converter.BaseMapperConfig;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

@AnalyzeClasses(packages = "io.github.kevin.codify.converter", importOptions = ImportOption.DoNotIncludeTests.class)
class ConverterMappingArchTest {

    @ArchTest
    static final ArchRule converterMappersMustUseSharedConfig =
            classes().that().resideInAPackage("io.github.kevin.codify.converter..")
                    .and().areAnnotatedWith(Mapper.class)
                    .should(useSharedMapperConfig())
                    .because("存量与代码生成转换器必须共享同一套 MapStruct 严格映射约定");

    @ArchTest
    static final ArchRule converterMappersMustNotWeakenUnmappedTargetPolicy =
            classes().that().resideInAPackage("io.github.kevin.codify.converter..")
                    .and().areAnnotatedWith(Mapper.class)
                    .should(notOverrideStrictUnmappedTargetPolicy())
                    .because("禁止通过局部 unmappedTargetPolicy=IGNORE 绕过共享严格策略");

    private static ArchCondition<JavaClass> useSharedMapperConfig() {
        return new ArchCondition<>("引用 " + BaseMapperConfig.class.getName()) {
            @Override
            public void check(JavaClass mapperClass, ConditionEvents events) {
                JavaAnnotation<?> mapper = mapperClass.getAnnotationOfType(Mapper.class.getName());
                Object config = mapper.get("config").orElse(null);
                if (!(config instanceof JavaClass configClass)
                        || !configClass.isEquivalentTo(BaseMapperConfig.class)) {
                    events.add(SimpleConditionEvent.violated(mapperClass,
                            mapperClass.getFullName() + " 必须声明 @Mapper(config = BaseMapperConfig.class)"));
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notOverrideStrictUnmappedTargetPolicy() {
        return new ArchCondition<>("不降低 unmappedTargetPolicy") {
            @Override
            public void check(JavaClass mapperClass, ConditionEvents events) {
                JavaAnnotation<?> mapper = mapperClass.getAnnotationOfType(Mapper.class.getName());
                if (mapper.hasExplicitlyDeclaredProperty("unmappedTargetPolicy")
                        && mapper.get("unmappedTargetPolicy").orElse(null) != ReportingPolicy.ERROR) {
                    events.add(SimpleConditionEvent.violated(mapperClass,
                            mapperClass.getFullName() + " 不得覆盖共享的 unmappedTargetPolicy=ERROR"));
                }
            }
        };
    }
}
