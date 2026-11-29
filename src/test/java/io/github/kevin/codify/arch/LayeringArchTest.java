package io.github.kevin.codify.arch;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaGenericArrayType;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaParameterizedType;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.domain.JavaTypeVariable;
import com.tngtech.archunit.core.domain.JavaWildcardType;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import io.github.kevin.codify.service.base.AbstractCrudService;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

@AnalyzeClasses(packages = "io.github.kevin.codify", importOptions = ImportOption.DoNotIncludeTests.class)
class LayeringArchTest {

    private static final String ROOT = "io.github.kevin.codify";
    private static final Set<String> SQL_ANNOTATIONS = Set.of(
            "org.apache.ibatis.annotations.Select",
            "org.apache.ibatis.annotations.Update",
            "org.apache.ibatis.annotations.Insert",
            "org.apache.ibatis.annotations.Delete");
    private static final Set<String> PERSISTENCE_API_TYPES = Set.of(
            "com.baomidou.mybatisplus.core.metadata.IPage",
            "com.baomidou.mybatisplus.core.metadata.Page",
            "com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper");
    private static final Set<String> SHARED_DOMAIN_MAPPERS = Set.of("UserMapper", "HostMapper", "OrganizationMapper");
    private static final Set<String> FIELD_INJECTION_ANNOTATIONS = Set.of(
            "org.springframework.beans.factory.annotation.Autowired",
            "jakarta.annotation.Resource",
            "javax.annotation.Resource",
            "com.google.inject.Inject");
    private static final Set<String> ALLOWED_FOREIGN_MAPPERS = Set.of(
            "CourseServiceImpl->UserMapper",
            "ExamRecordServiceImpl->UserMapper",
            "ExamRecordServiceImpl->HostMapper",
            "ExamRecordServiceImpl->OrganizationMapper",
            "ExamServiceImpl->UserMapper",
            "ExamServiceImpl->OrganizationMapper",
            "ExamServiceImpl->HostMapper",
            "ExamSessionServiceImpl->UserMapper",
            "ExamSessionServiceImpl->OrganizationMapper",
            "ExamQuestionServiceImpl->UserMapper",
            "ExamAccessServiceImpl->HostMapper",
            "HostGroupServiceImpl->HostMapper",
            "DashboardServiceImpl->HostMapper",
            "DashboardServiceImpl->OrganizationMapper",
            "OrganizationServiceImpl->UserMapper",
            "PracticeServiceImpl->UserMapper",
            "UserServiceImpl->OrganizationMapper");

    @ArchTest
    static final ArchRule mapperMustNotDependOnWebLayer =
            noClasses().that().resideInAPackage(ROOT + ".mapper..")
                    .should().dependOnClassesThat().resideInAPackage(ROOT + ".web..")
                    .because("Mapper 是数据层，复杂查询投影不得依赖 web 层 VO");

    @ArchTest
    static final ArchRule controllerMustNotDependOnEntityOrConverter =
            noClasses().that().areAnnotatedWith(RestController.class)
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(ROOT + ".entity..", ROOT + ".converter..")
                    .because("Controller 只与 Service、DTO、VO 和 PageResult 打交道");

    @ArchTest
    static final ArchRule publicApiMustNotExposePaginationInternals =
            methods().that().arePublic()
                    .and().areDeclaredInClassesThat()
                    .resideInAnyPackage(ROOT + ".web.controller..", ROOT + ".service")
                    .should(notExposeTypesInSignature(PERSISTENCE_API_TYPES))
                    .because("公共分页统一 PageResult，持久层类型不得进入 Controller 与 Service 接口签名");

    @ArchTest
    static final ArchRule serviceInterfacesMustNotExposeEntities =
            methods().that().arePublic()
                    .and().areDeclaredInClassesThat().areInterfaces()
                    .and().areDeclaredInClassesThat().resideInAPackage(ROOT + ".service")
                    .should(notExposeTypesInSignature(Set.of(ROOT + ".entity")))
                    .because("Service 接口只暴露 DTO、VO、PageResult 和原始 ID");

    @ArchTest
    static final ArchRule mapperMustNotUseSqlAnnotations =
            noMethods().that().areDeclaredInClassesThat().resideInAPackage(ROOT + ".mapper..")
                    .should(useSqlAnnotation())
                    .because("Mapper SQL 统一放在 resources/mapper/*.xml，便于复用与审查");

    @ArchTest
    static final ArchRule crossDomainMapperWhitelist =
            classes().that().resideInAPackage(ROOT + ".service.impl..")
                    .should(dependOnlyOnAllowedSharedMappers())
                    .because("共享用户、主机和组织数据须经对方 Service，既有聚合例外仅限明确登记");

    @ArchTest
    static final ArchRule crudServiceSubclassesMustInjectMapperThroughPublicConstructor =
            classes().that().areAssignableTo(AbstractCrudService.class)
                    .should(injectMapperThroughPublicConstructor())
                    .because("CRUD 子类必须通过 public 构造器显式调用 super(BaseMapper)，保留 Spring 泛型 Mapper 注入");

    @ArchTest
    static final ArchRule crudServicesMustNotFieldInjectBaseMapper =
            fields().that().areDeclaredInClassesThat().areAssignableTo(AbstractCrudService.class)
                    .should(notFieldInjectBaseMapper())
                    .because("baseMapper 必须由构造器注入并声明为 final，禁止字段注入");

    @ArchTest
    static final ArchRule controllersMustNotDependOnMappers =
            noClasses().that().areAnnotatedWith(RestController.class)
                    .should().dependOnClassesThat().resideInAPackage(ROOT + ".mapper..")
                    .because("Controller 必须经 Service 访问数据，不能绕过业务与数据范围校验");

    private static ArchCondition<JavaClass> injectMapperThroughPublicConstructor() {
        return new ArchCondition<>("至少一个 public 构造器接收 BaseMapper 并显式调用 super(BaseMapper)") {
            @Override
            public void check(JavaClass serviceClass, ConditionEvents events) {
                if (serviceClass.isEquivalentTo(AbstractCrudService.class)) {
                    events.add(SimpleConditionEvent.satisfied(serviceClass, "基类本身不属于子类约束"));
                    return;
                }
                boolean valid = serviceClass.getConstructors().stream()
                        .anyMatch(LayeringArchTest::injectsMapperThroughSuper);
                events.add(valid
                        ? SimpleConditionEvent.satisfied(serviceClass, "主 Mapper 已通过 public 构造器注入")
                        : SimpleConditionEvent.violated(serviceClass,
                                serviceClass.getFullName() + " 缺少接收 BaseMapper 并调用 super(BaseMapper) 的 public 构造器"));
            }
        };
    }

    private static boolean injectsMapperThroughSuper(JavaConstructor constructor) {
        if (!constructor.getModifiers().contains(JavaModifier.PUBLIC)) {
            return false;
        }
        boolean acceptsMapper = constructor.getRawParameterTypes().stream()
                .anyMatch(type -> type.isAssignableTo(BaseMapper.class));
        if (!acceptsMapper) {
            return false;
        }
        return constructor.getConstructorCallsFromSelf().stream().anyMatch(call ->
                call.getTargetOwner().isEquivalentTo(AbstractCrudService.class)
                        && call.getTarget().getRawParameterTypes().size() == 1
                        && call.getTarget().getRawParameterTypes().get(0).isEquivalentTo(BaseMapper.class));
    }

    private static ArchCondition<JavaField> notFieldInjectBaseMapper() {
        return new ArchCondition<>("baseMapper 不是字段注入") {
            @Override
            public void check(JavaField field, ConditionEvents events) {
                if (!"baseMapper".equals(field.getName())
                        || !field.getRawType().isAssignableTo(BaseMapper.class)) {
                    events.add(SimpleConditionEvent.satisfied(field, "非 baseMapper 字段"));
                    return;
                }
                boolean injected = field.getAnnotations().stream()
                        .map(JavaAnnotation::getRawType)
                        .map(JavaClass::getName)
                        .anyMatch(FIELD_INJECTION_ANNOTATIONS::contains);
                boolean valid = field.getModifiers().contains(JavaModifier.FINAL) && !injected;
                events.add(valid
                        ? SimpleConditionEvent.satisfied(field, "baseMapper 为 final 构造注入字段")
                        : SimpleConditionEvent.violated(field,
                                field.getFullName() + " 必须为 final，且不得使用字段注入注解"));
            }
        };
    }

    private static ArchCondition<JavaClass> dependOnlyOnAllowedSharedMappers() {
        return new ArchCondition<>("共享 Mapper 依赖仅在登记范围内") {
            @Override
            public void check(JavaClass implClass, ConditionEvents events) {
                String ownMapper = implClass.getSimpleName().replace("ServiceImpl", "Mapper");
                implClass.getDirectDependenciesFromSelf().stream()
                        .map(dependency -> dependency.getTargetClass())
                        .filter(target -> ROOT.concat(".mapper").equals(target.getPackageName()))
                        .filter(target -> SHARED_DOMAIN_MAPPERS.contains(target.getSimpleName()))
                        .filter(target -> !target.getSimpleName().equals(ownMapper))
                        .forEach(target -> {
                            String pair = implClass.getSimpleName() + "->" + target.getSimpleName();
                            if (!ALLOWED_FOREIGN_MAPPERS.contains(pair)) {
                                events.add(SimpleConditionEvent.violated(implClass,
                                        pair + " 未登记，请改调对方 Service"));
                            }
                        });
            }
        };
    }

    private static ArchCondition<JavaMethod> useSqlAnnotation() {
        return new ArchCondition<>("不使用 MyBatis SQL 注解") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                method.getAnnotations().stream()
                        .filter(annotation -> SQL_ANNOTATIONS.contains(annotation.getRawType().getName()))
                        .forEach(annotation -> events.add(SimpleConditionEvent.violated(method,
                                method.getFullName() + " 使用了 " + annotation.getRawType().getName())));
            }
        };
    }

    private static ArchCondition<JavaMethod> notExposeTypesInSignature(Set<String> forbidden) {
        return new ArchCondition<>("方法签名不暴露 " + forbidden) {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                List<JavaType> types = new ArrayList<>();
                types.add(method.getReturnType());
                types.addAll(method.getParameterTypes());
                types.add(method.getRawReturnType());
                types.addAll(method.getRawParameterTypes());
                Set<String> exposed = new LinkedHashSet<>();
                types.forEach(type -> collectForbiddenNames(type, forbidden, exposed));
                if (!exposed.isEmpty()) {
                    events.add(SimpleConditionEvent.violated(method,
                            method.getFullName() + " 暴露了 " + exposed));
                }
            }
        };
    }

    private static void collectForbiddenNames(JavaType type, Set<String> forbidden, Set<String> out) {
        if (type == null) {
            return;
        }
        String name = type.toErasure().getName();
        if (forbidden.stream().anyMatch(value -> name.equals(value) || name.startsWith(value + "."))) {
            out.add(name);
        }
        if (type instanceof JavaParameterizedType parameterized) {
            parameterized.getActualTypeArguments().forEach(arg -> collectForbiddenNames(arg, forbidden, out));
        } else if (type instanceof JavaGenericArrayType array) {
            collectForbiddenNames(array.getComponentType(), forbidden, out);
        } else if (type instanceof JavaWildcardType wildcard) {
            wildcard.getUpperBounds().forEach(bound -> collectForbiddenNames(bound, forbidden, out));
            wildcard.getLowerBounds().forEach(bound -> collectForbiddenNames(bound, forbidden, out));
        } else if (type instanceof JavaTypeVariable<?> variable) {
            variable.getBounds().forEach(bound -> collectForbiddenNames(bound, forbidden, out));
        }
    }
}
