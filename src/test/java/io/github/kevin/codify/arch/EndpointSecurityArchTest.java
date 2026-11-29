package io.github.kevin.codify.arch;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.tngtech.archunit.core.domain.JavaClass;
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
import io.github.kevin.codify.common.annotation.OperationLog;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

@AnalyzeClasses(packages = "io.github.kevin.codify", importOptions = ImportOption.DoNotIncludeTests.class)
class EndpointSecurityArchTest {

    private static final String ROOT = "io.github.kevin.codify";
    private static final Pattern PERMISSION_CODE =
            Pattern.compile("[a-z][a-z0-9-]*(?::[a-z][a-z0-9-]*)+");
    private static final Set<String> PUBLIC_ENDPOINTS = Set.of(
            "io.github.kevin.codify.web.controller.AuthController#login",
            "io.github.kevin.codify.web.controller.AuthController#loginV1",
            "io.github.kevin.codify.web.controller.AuthController#refresh",
            "io.github.kevin.codify.web.controller.AuthController#logout",
            "io.github.kevin.codify.web.controller.AuthController#logoutV1",
            "io.github.kevin.codify.web.controller.AuthController#codes",
            "io.github.kevin.codify.web.controller.MenuController#all",
            "io.github.kevin.codify.web.controller.MenuController#index",
            "io.github.kevin.codify.ide.IdeAuthorizeController#authorize",
            "io.github.kevin.codify.workspace.PreviewController#serve",
            "io.github.kevin.codify.workspace.PreviewController#collector",
            "io.github.kevin.codify.workspace.PreviewController#vendorVue",
            "io.github.kevin.codify.workspace.PreviewController#serveSnapshot",
            "io.github.kevin.codify.workspace.PreviewController#serveHelp");

    @ArchTest
    static final ArchRule everyEndpointMustDeclareAuthorization =
            methods().that().areDeclaredInClassesThat()
                    .resideInAnyPackage(ROOT + ".web.controller..", ROOT + ".codegen.controller..",
                            ROOT + ".ide..", ROOT + ".workspace..")
                    .should(declareAuthorization())
                    .because("端点默认拒绝：必须声明业务权限或角色，公开端点仅限精确登记的方法");

    @ArchTest
    static final ArchRule everyWriteEndpointMustBeAudited =
            methods().that().areDeclaredInClassesThat()
                    .resideInAnyPackage(ROOT + ".web.controller..", ROOT + ".codegen.controller..",
                            ROOT + ".ide..", ROOT + ".workspace..")
                    .should(auditWriteEndpoint())
                    .because("POST、PUT、PATCH、DELETE 端点必须记录操作审计");

    @ArchTest
    static final ArchRule requestBodyModelsMustBeValidated =
            methods().that().areDeclaredInClassesThat()
                    .resideInAnyPackage(ROOT + ".web.controller..", ROOT + ".codegen.controller..",
                            ROOT + ".ide..", ROOT + ".workspace..")
                    .should(validateRequestBody())
                    .because("请求体必须显式启用 Bean Validation，不得依赖调用方自觉校验");

    @ArchTest
    static final ArchRule paginationParametersMustBeCappedAtOneHundred =
            methods().that().areDeclaredInClassesThat().areAnnotatedWith(
                            org.springframework.web.bind.annotation.RestController.class)
                    .should(limitPaginationParameters())
                    .because("分页上限必须在请求层显式限制为 100，并由 @Validated 启用校验");

    @ArchTest
    static final ArchRule serviceImplementationPublicMethodsMustHidePersistenceTypes =
            methods().that().arePublic()
                    .and().areDeclaredInClassesThat().areAnnotatedWith(Service.class)
                    .should(notExposeTypesInSignature(Set.of(
                            ROOT + ".entity",
                            "com.baomidou.mybatisplus.core.metadata.IPage",
                            "com.baomidou.mybatisplus.extension.plugins.pagination.Page",
                            "com.baomidou.mybatisplus.core.conditions.Wrapper",
                            "com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper",
                            "com.baomidou.mybatisplus.core.conditions.query.QueryWrapper",
                            "com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper",
                            "com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper")))
                    .because("Service 实现公共签名只能暴露 DTO、PageResult 和原始 ID，禁止实体与持久层类型");

    private static ArchCondition<JavaMethod> declareAuthorization() {
        return new ArchCondition<>("声明端点业务授权") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                if (!isEndpoint(method)) {
                    events.add(SimpleConditionEvent.satisfied(method, "非 HTTP 端点"));
                    return;
                }
                String key = method.getOwner().getName() + "#" + method.getName();
                if (PUBLIC_ENDPOINTS.contains(key)
                        || method.isAnnotatedWith(SaCheckPermission.class)
                        || method.isAnnotatedWith(SaCheckRole.class)) {
                    events.add(SimpleConditionEvent.satisfied(method, "已声明业务授权或精确公开白名单"));
                    return;
                }
                events.add(SimpleConditionEvent.violated(method,
                        method.getFullName() + " 缺少 @SaCheckPermission 或 @SaCheckRole；仅登录不算业务授权"));
            }
        };
    }

    private static ArchCondition<JavaMethod> auditWriteEndpoint() {
        return new ArchCondition<>("写端点具备操作审计") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                if (!isWriteEndpoint(method)) {
                    events.add(SimpleConditionEvent.satisfied(method, "非写端点"));
                    return;
                }
                if (!method.isAnnotatedWith(OperationLog.class)) {
                    events.add(SimpleConditionEvent.violated(method,
                            method.getFullName() + " 缺少完整 @OperationLog(value, menuName)"));
                    return;
                }
                OperationLog log = method.getAnnotationOfType(OperationLog.class);
                if (log.value().isBlank() || log.menuName().isBlank()) {
                    events.add(SimpleConditionEvent.violated(method,
                            method.getFullName() + " 缺少完整 @OperationLog(value, menuName)"));
                    return;
                }
                events.add(SimpleConditionEvent.satisfied(method, "已声明操作审计"));
            }
        };
    }

    private static ArchCondition<JavaMethod> validateRequestBody() {
        return new ArchCondition<>("请求体启用 Bean Validation") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                boolean hasUnvalidatedModelBody = method.getParameters().stream().anyMatch(parameter ->
                        parameter.isAnnotatedWith(RequestBody.class)
                                && !"java.lang.String".equals(parameter.getRawType().getName())
                                && !parameter.isAnnotatedWith(jakarta.validation.Valid.class));
                if (hasUnvalidatedModelBody) {
                    events.add(SimpleConditionEvent.violated(method,
                            method.getFullName() + " 的 @RequestBody 模型缺少 @Valid"));
                    return;
                }
                events.add(SimpleConditionEvent.satisfied(method, "请求体验证合规"));
            }
        };
    }

    private static ArchCondition<JavaMethod> limitPaginationParameters() {
        return new ArchCondition<>("分页参数上限为 100") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                var paginationParameters = method.getParameters().stream()
                        .filter(parameter -> Set.of("long", "int", "java.lang.Long", "java.lang.Integer")
                                .contains(parameter.getRawType().getName()))
                        .filter(parameter -> parameter.tryGetAnnotationOfType(RequestParam.class)
                                .map(RequestParam::defaultValue)
                                .filter(value -> value.matches("\\d+"))
                                .map(Long::parseLong)
                                .filter(value -> value > 1)
                                .isPresent())
                        .toList();
                if (paginationParameters.isEmpty()) {
                    events.add(SimpleConditionEvent.satisfied(method, "非分页参数"));
                    return;
                }
                boolean capped = paginationParameters.stream()
                        .allMatch(parameter -> parameter.isAnnotatedWith(jakarta.validation.constraints.Max.class)
                                && parameter.getAnnotationOfType(jakarta.validation.constraints.Max.class).value() == 100);
                if (!capped || !method.getOwner().isAnnotatedWith(Validated.class)) {
                    events.add(SimpleConditionEvent.violated(method,
                            method.getFullName() + " 的分页参数缺少 @Max(100) 或 Controller 缺少 @Validated"));
                    return;
                }
                events.add(SimpleConditionEvent.satisfied(method, "分页参数已限制为 100"));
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
                Set<String> visitedRecords = new LinkedHashSet<>();
                types.forEach(type -> collectForbiddenNames(type, forbidden, exposed, visitedRecords));
                if (!exposed.isEmpty()) {
                    events.add(SimpleConditionEvent.violated(method,
                            method.getFullName() + " 暴露了 " + exposed));
                } else {
                    events.add(SimpleConditionEvent.satisfied(method, "公共签名未暴露持久层类型"));
                }
            }
        };
    }

    private static void collectForbiddenNames(JavaType type, Set<String> forbidden, Set<String> out,
                                              Set<String> visitedRecords) {
        if (type == null) {
            return;
        }
        String name = type.toErasure().getName();
        if (forbidden.stream().anyMatch(value -> name.equals(value) || name.startsWith(value + "."))) {
            out.add(name);
        }
        if (type instanceof JavaClass javaClass) {
            forbidden.stream()
                    .filter(value -> !value.equals(ROOT + ".entity"))
                    .filter(javaClass::isAssignableTo)
                    .forEach(out::add);
            if (javaClass.isRecord() && visitedRecords.add(name)) {
                javaClass.getFields().stream()
                        .filter(field -> !field.getModifiers().contains(JavaModifier.STATIC))
                        .forEach(field -> collectForbiddenNames(field.getType(), forbidden, out,
                                visitedRecords));
            }
        }
        if (type instanceof JavaParameterizedType parameterized) {
            parameterized.getActualTypeArguments().forEach(arg ->
                    collectForbiddenNames(arg, forbidden, out, visitedRecords));
        } else if (type instanceof JavaGenericArrayType array) {
            collectForbiddenNames(array.getComponentType(), forbidden, out, visitedRecords);
        } else if (type instanceof JavaWildcardType wildcard) {
            wildcard.getUpperBounds().forEach(bound ->
                    collectForbiddenNames(bound, forbidden, out, visitedRecords));
            wildcard.getLowerBounds().forEach(bound ->
                    collectForbiddenNames(bound, forbidden, out, visitedRecords));
        } else if (type instanceof JavaTypeVariable<?> variable) {
            variable.getBounds().forEach(bound ->
                    collectForbiddenNames(bound, forbidden, out, visitedRecords));
        }
    }

    private static boolean isEndpoint(JavaMethod method) {
        return method.isAnnotatedWith(GetMapping.class)
                || method.isAnnotatedWith(PostMapping.class)
                || method.isAnnotatedWith(PutMapping.class)
                || method.isAnnotatedWith(PatchMapping.class)
                || method.isAnnotatedWith(DeleteMapping.class)
                || method.isAnnotatedWith(RequestMapping.class);
    }

    private static boolean isWriteEndpoint(JavaMethod method) {
        return method.isAnnotatedWith(PostMapping.class)
                || method.isAnnotatedWith(PutMapping.class)
                || method.isAnnotatedWith(PatchMapping.class)
                || method.isAnnotatedWith(DeleteMapping.class);
    }

    @ArchTest
    static final ArchRule permissionCodesMustUseResourceActionFormat =
            methods().that().areDeclaredInClassesThat()
                    .resideInAnyPackage(ROOT + ".web.controller..", ROOT + ".codegen.controller..",
                            ROOT + ".ide..", ROOT + ".workspace..")
                    .should(useCanonicalPermissionCode())
                    .because("权限码统一为 资源:动作，禁止历史 camelCase 或空权限码");

    private static ArchCondition<JavaMethod> useCanonicalPermissionCode() {
        return new ArchCondition<>("权限码符合资源:动作格式") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                if (!method.isAnnotatedWith(SaCheckPermission.class)) {
                    events.add(SimpleConditionEvent.satisfied(method, "未声明权限码"));
                    return;
                }
                SaCheckPermission permission = method.getAnnotationOfType(SaCheckPermission.class);
                String value = String.join(",", permission.value());
                if (value.isBlank() || java.util.Arrays.stream(permission.value())
                        .anyMatch(code -> !PERMISSION_CODE.matcher(code).matches())) {
                    events.add(SimpleConditionEvent.violated(method,
                            method.getFullName() + " 使用了非法权限码 " + value));
                    return;
                }
                events.add(SimpleConditionEvent.satisfied(method, "权限码格式合规"));
            }
        };
    }
}
