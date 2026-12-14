package io.github.kevin.codify.web.controller;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import io.github.kevin.codify.codegen.controller.CodeGenController;
import io.github.kevin.codify.ide.IdeAuthorizeController;
import io.github.kevin.codify.workspace.PreviewController;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Controller 端点权限契约")
class ControllerPermissionContractTest {

    @ParameterizedTest(name = "{0}")
    @MethodSource("endpointPermissions")
    void endpointUsesExpectedBusinessPermissions(Class<?> owner, String methodName, String[] expected) {
        SaCheckPermission permission = endpoint(owner, methodName).getAnnotation(SaCheckPermission.class);
        assertNotNull(permission, owner.getSimpleName() + "#" + methodName + " 必须声明业务权限");
        assertArrayEquals(expected, permission.value());
    }

    static Stream<Arguments> endpointPermissions() {
        String[] selfDashboard = {"self:dashboard:view"};
        String[] selfSnapshot = {"self:snapshot:manage"};
        String[] selfShare = {"self:share:access"};
        String[] selfHelp = {"self:help:manage", "edu:course:list"};
        String[] assignmentRead = {"edu:assignment:list", "edu:assignment:view"};
        String[] submissionRead = {"edu:submission:list", "edu:submission:create"};
        return Stream.of(
                Arguments.of(UserController.class, "info", new String[]{"self:profile:view"}),
                Arguments.of(UserController.class, "changePassword", new String[]{"self:password:update"}),
                Arguments.of(DashboardController.class, "stats", selfDashboard),
                Arguments.of(DashboardController.class, "dashboard", selfDashboard),
                Arguments.of(ProgressController.class, "progress", new String[]{"self:progress:view"}),
                Arguments.of(MessageController.class, "list", new String[]{"self:message:view"}),
                Arguments.of(MessageController.class, "unreadCount", new String[]{"self:message:view"}),
                Arguments.of(MessageController.class, "markRead", new String[]{"self:message:update"}),
                Arguments.of(MessageController.class, "markAllRead", new String[]{"self:message:update"}),
                Arguments.of(BrowserErrorController.class, "report", new String[]{"self:browser-error:report"}),
                Arguments.of(WatermarkConfigController.class, "get", new String[]{"self:watermark:view"}),
                Arguments.of(UploadController.class, "upload", new String[]{"self:image:upload"}),
                Arguments.of(LearningRecordController.class, "start", new String[]{"self:learning:manage"}),
                Arguments.of(LearningRecordController.class, "heartbeat", new String[]{"self:learning:manage"}),
                Arguments.of(LearningRecordController.class, "complete", new String[]{"self:learning:manage"}),
                Arguments.of(SysMenuController.class, "tree", new String[]{"menu:list"}),
                Arguments.of(AssignmentController.class, "list", assignmentRead),
                Arguments.of(CourseController.class, "listVisible", new String[]{"edu:course:mine"}),
                Arguments.of(CourseController.class, "listClasses", new String[]{"edu:course:list"}),
                Arguments.of(CourseController.class, "listEnrollments", new String[]{"edu:course:list"}),
                Arguments.of(SubmissionController.class, "detail", submissionRead),
                Arguments.of(SubmissionController.class, "mySubmissions", new String[]{"edu:submission:create"}),
                Arguments.of(SubmissionController.class, "groupGrades", new String[]{"edu:submission:list"}),
                Arguments.of(SubmissionController.class, "gradeGroup",
                        new String[]{"edu:submission:grade:group"}),
                Arguments.of(SubmissionController.class, "retrySync", submissionRead),
                Arguments.of(SubmissionController.class, "giteaBranches", new String[]{"edu:submission:list"}),
                Arguments.of(SubmissionController.class, "giteaTree", new String[]{"edu:submission:list"}),
                Arguments.of(SubmissionController.class, "giteaCommits", new String[]{"edu:submission:list"}),
                Arguments.of(SubmissionController.class, "exportAssignment", new String[]{"edu:submission:download"}),
                Arguments.of(SubmissionController.class, "giteaFile", new String[]{"edu:submission:list"}),
                Arguments.of(SubmissionController.class, "preview", submissionRead),
                Arguments.of(SubmissionController.class, "archive",
                        new String[]{"edu:submission:download", "edu:submission:create"}),
                Arguments.of(SnapshotController.class, "page", selfSnapshot),
                Arguments.of(SnapshotController.class, "create", selfSnapshot),
                Arguments.of(SnapshotController.class, "diff", selfSnapshot),
                Arguments.of(SnapshotController.class, "readFileAt", selfSnapshot),
                Arguments.of(SnapshotController.class, "listFilesAt", selfSnapshot),
                Arguments.of(SnapshotController.class, "rollback", selfSnapshot),
                Arguments.of(SnapshotController.class, "giteaRepository", selfSnapshot),
                Arguments.of(SnapshotController.class, "archive", selfSnapshot),
                Arguments.of(ShareController.class, "access", selfShare),
                Arguments.of(ShareController.class, "file", selfShare),
                Arguments.of(ShareController.class, "archive", selfShare),
                Arguments.of(ShareController.class, "comments", selfShare),
                Arguments.of(HelpRequestController.class, "collect", selfHelp),
                Arguments.of(HelpRequestController.class, "create", selfHelp),
                Arguments.of(HelpRequestController.class, "list", selfHelp),
                Arguments.of(HelpRequestController.class, "changeStatus", selfHelp),
                Arguments.of(HelpRequestController.class, "addComment", selfHelp),
                Arguments.of(HelpRequestController.class, "comments", selfHelp),
                Arguments.of(HelpRequestController.class, "shareUrl", selfHelp),
                Arguments.of(HelpRequestController.class, "createShareLink", selfHelp),
                Arguments.of(HelpRequestController.class, "revokeShareLink", selfHelp),
                Arguments.of(ExamController.class, "my", new String[]{"exam:take"}),
                Arguments.of(ExamController.class, "enter", new String[]{"exam:take"}),
                Arguments.of(ExamController.class, "examHosts", new String[]{"exam:take"}),
                Arguments.of(ExamSessionController.class, "saveAnswer", new String[]{"exam:take"}),
                Arguments.of(ExamSessionController.class, "submit", new String[]{"exam:take"}),
                Arguments.of(ExamSessionController.class, "result", new String[]{"exam:result:view"}),
                Arguments.of(ExamQuestionController.class, "practiceView", new String[]{"exam:practice"}),
                Arguments.of(ExamRecordController.class, "start", new String[]{"exam:practice"}),
                Arguments.of(ExamRecordController.class, "page", new String[]{"exam:record:list"}),
                Arguments.of(ExamRecordController.class, "get", new String[]{"exam:record:list"}),
                Arguments.of(ExamRecordController.class, "search", new String[]{"exam:record:list"}),
                Arguments.of(ExamRecordController.class, "detail", new String[]{"exam:record:list"}),
                Arguments.of(ExamRecordController.class, "adjustScore", new String[]{"exam:record:adjust"}),
                Arguments.of(ExamRecordController.class, "adjustLogs", new String[]{"exam:record:list"}),
                Arguments.of(ExamRecordController.class, "regrade", new String[]{"exam:grade"}),
                Arguments.of(ExamRecordController.class, "saveTranscript", new String[]{"exam:practice"}),
                Arguments.of(ExamRecordController.class, "getTranscript", new String[]{"exam:paper:review"}),
                Arguments.of(ExamRecordController.class, "finish", new String[]{"exam:practice"}),
                Arguments.of(ExamRecordController.class, "draft", new String[]{"exam:practice"}),
                Arguments.of(ExamRecordController.class, "codeStart", new String[]{"exam:practice"}),
                Arguments.of(ExamRecordController.class, "submitCode", new String[]{"exam:practice"}),
                Arguments.of(ExamRecordController.class, "revoke", new String[]{"exam:practice"}),
                Arguments.of(ExamRecordController.class, "delete", new String[]{"exam:practice"}),
                Arguments.of(ExamRecordController.class, "codeFiles", new String[]{"exam:record:list"}),
                Arguments.of(ExamRecordController.class, "codeFile", new String[]{"exam:record:list"}),
                // V20 课程案例模板：读=list，写=add/update/delete，学生侧无授权码
                Arguments.of(CourseTemplateController.class, "detail",
                        new String[]{"edu:course-template:list"}),
                Arguments.of(CourseTemplateController.class, "upload",
                        new String[]{"edu:course-template:add"}),
                Arguments.of(CourseTemplateController.class, "saveFile",
                        new String[]{"edu:course-template:update"}),
                Arguments.of(CourseTemplateController.class, "delete",
                        new String[]{"edu:course-template:delete"}));
    }

    @Test
    void platformConfigRemainsSuperAdminOnly() throws Exception {
        SaCheckRole listRole = SysConfigController.class.getDeclaredMethod("list")
                .getAnnotation(SaCheckRole.class);
        SaCheckRole putRole = endpoint(SysConfigController.class, "put").getAnnotation(SaCheckRole.class);
        assertNotNull(listRole);
        assertNotNull(putRole);
        assertArrayEquals(new String[]{"super-admin"}, listRole.value());
        assertArrayEquals(new String[]{"super-admin"}, putRole.value());
        assertPublic(AuthController.class, "login");
        assertPublic(MenuController.class, "all");
        assertPublic(IdeAuthorizeController.class, "authorize");
        assertPublic(PreviewController.class, "serve");
    }

    private static void assertPublic(Class<?> owner, String methodName) {
        Method method = endpoint(owner, methodName);
        assertNull(method.getAnnotation(SaCheckPermission.class), method + " 不属于公开白名单");
        assertNull(method.getAnnotation(SaCheckRole.class), method + " 不属于公开白名单");
    }

    @Test
    void representativeManagementAndPublicEndpointsKeepExistingContracts() {
        assertArrayEquals(new String[]{"user:update"},
                endpoint(UserController.class, "update").getAnnotation(SaCheckPermission.class).value());
        assertArrayEquals(new String[]{"codegen:generate"},
                endpoint(CodeGenController.class, "generate").getAnnotation(SaCheckPermission.class).value());
    }

    private static Method endpoint(Class<?> owner, String methodName) {
        Method method = Arrays.stream(owner.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(methodName))
                .reduce((first, second) -> {
                    throw new IllegalStateException(owner.getName() + "#" + methodName + " 不唯一");
                })
                .orElseThrow(() -> new IllegalStateException(owner.getName() + "#" + methodName));
        return method;
    }
}
