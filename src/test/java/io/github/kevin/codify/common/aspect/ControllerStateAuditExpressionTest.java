package io.github.kevin.codify.common.aspect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import java.beans.Introspector;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.expression.BeanFactoryResolver;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Service;

class ControllerStateAuditExpressionTest {

    private static final List<Endpoint> ENDPOINTS = List.of(
            new Endpoint("AssignmentController", "update", "assignmentService"),
            new Endpoint("CourseController", "update", "courseServiceImpl"),
            new Endpoint("ChapterController", "update", "chapterServiceImpl"),
            new Endpoint("HostController", "update", "hostServiceImpl"),
            new Endpoint("HostGroupController", "update", "hostGroupServiceImpl"),
            new Endpoint("OrganizationController", "update", "organizationServiceImpl"),
            new Endpoint("PermissionController", "update", "permissionServiceImpl"),
            new Endpoint("QuickCommandGroupController", "update", "quickCommandGroupServiceImpl"),
            new Endpoint("QuickCommandController", "update", "quickCommandServiceImpl"),
            new Endpoint("RoleController", "update", "roleServiceImpl"),
            new Endpoint("SysMenuController", "update", "sysMenuServiceImpl"),
            new Endpoint("UserController", "update", "userServiceImpl"),
            new Endpoint("ExamController", "publish", "examServiceImpl"),
            new Endpoint("ExamController", "withdraw", "examServiceImpl"),
            new Endpoint("HelpRequestController", "changeStatus", "helpRequestFacadeServiceImpl"));

    private static final Map<String, String> SERVICE_IMPLEMENTATIONS = Map.ofEntries(
            Map.entry("assignmentService", "io.github.kevin.codify.workspace.AssignmentService"),
            Map.entry("courseServiceImpl", "io.github.kevin.codify.service.impl.CourseServiceImpl"),
            Map.entry("chapterServiceImpl", "io.github.kevin.codify.service.impl.ChapterServiceImpl"),
            Map.entry("hostServiceImpl", "io.github.kevin.codify.service.impl.HostServiceImpl"),
            Map.entry("hostGroupServiceImpl", "io.github.kevin.codify.service.impl.HostGroupServiceImpl"),
            Map.entry("organizationServiceImpl", "io.github.kevin.codify.service.impl.OrganizationServiceImpl"),
            Map.entry("permissionServiceImpl", "io.github.kevin.codify.service.impl.PermissionServiceImpl"),
            Map.entry("quickCommandGroupServiceImpl",
                    "io.github.kevin.codify.service.impl.QuickCommandGroupServiceImpl"),
            Map.entry("quickCommandServiceImpl", "io.github.kevin.codify.service.impl.QuickCommandServiceImpl"),
            Map.entry("roleServiceImpl", "io.github.kevin.codify.service.impl.RoleServiceImpl"),
            Map.entry("sysMenuServiceImpl", "io.github.kevin.codify.service.impl.SysMenuServiceImpl"),
            Map.entry("userServiceImpl", "io.github.kevin.codify.service.impl.UserServiceImpl"),
            Map.entry("examServiceImpl", "io.github.kevin.codify.service.impl.ExamServiceImpl"),
            Map.entry("helpRequestFacadeServiceImpl",
                    "io.github.kevin.codify.workspace.HelpRequestFacadeServiceImpl"));

    @Test
    void statusEndpointsResolveRealBeforeAndAfterExpressions() throws Exception {
        SpelExpressionParser parser = new SpelExpressionParser();
        for (Endpoint endpoint : ENDPOINTS) {
            Class<?> controller = Class.forName(
                    "io.github.kevin.codify.web.controller." + endpoint.controllerName());
            OperationLog annotation = java.util.Arrays.stream(controller.getDeclaredMethods())
                    .filter(method -> method.getName().equals(endpoint.methodName()))
                    .filter(method -> method.isAnnotationPresent(OperationLog.class))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("缺少审计注解: " + endpoint))
                    .getAnnotation(OperationLog.class);

            Class<?> implementation = Class.forName(SERVICE_IMPLEMENTATIONS.get(endpoint.beanName()));
            Service serviceAnnotation = implementation.getAnnotation(Service.class);
            String actualBeanName = serviceAnnotation.value().isBlank()
                    ? Introspector.decapitalize(implementation.getSimpleName()) : serviceAnnotation.value();
            assertThat(endpoint.beanName()).as("Spring Bean 名称: %s", endpoint).isEqualTo(actualBeanName);

            AuditStateService stateService = new AuditStateService();
            StaticApplicationContext beanFactory = new StaticApplicationContext();
            beanFactory.getBeanFactory().registerSingleton(endpoint.beanName(), stateService);
            StandardEvaluationContext context = new StandardEvaluationContext();
            context.setBeanResolver(new BeanFactoryResolver(beanFactory));
            context.setVariable("p0", 42L);
            context.setVariable("result", R.ok(new AuditState("AFTER")));

            Object before = parser.parseExpression(annotation.beforeState()).getValue(context);
            Object after = parser.parseExpression(annotation.afterState()).getValue(context);

            Object expectedBefore = endpoint.controllerName().equals("HostController") ? Boolean.TRUE : "BEFORE";
            Object expectedAfter = endpoint.controllerName().equals("HostController") ? Boolean.TRUE : "AFTER";
            assertThat(before).as("前置状态: %s", endpoint).isEqualTo(expectedBefore);
            assertThat(after).as("后置状态: %s", endpoint).isEqualTo(expectedAfter);
            assertThat(stateService.requestedId).as("审计读取目标: %s", endpoint).isEqualTo(42L);
            beanFactory.close();
        }
    }

    private record Endpoint(String controllerName, String methodName, String beanName) {
    }

    public static final class AuditState {
        private final String status;

        private AuditState(String status) {
            this.status = status;
        }

        public String getStatus() {
            return status;
        }

        public boolean getEnabled() {
            return true;
        }
    }

    public static final class AuditStateService {
        private Object requestedId;

        public AuditState get(Object id) {
            requestedId = id;
            return new AuditState("BEFORE");
        }

        public AuditState getById(Object id) {
            return get(id);
        }

        public String status(Object id) {
            requestedId = id;
            return "BEFORE";
        }

        public AuditState getUserDTOById(Object id) {
            return get(id);
        }
    }
}
