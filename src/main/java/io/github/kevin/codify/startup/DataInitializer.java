package io.github.kevin.codify.startup;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.entity.Permission;
import io.github.kevin.codify.entity.Role;
import io.github.kevin.codify.entity.RolePermission;
import io.github.kevin.codify.entity.SysMenu;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.entity.UserRole;
import io.github.kevin.codify.mapper.PermissionMapper;
import io.github.kevin.codify.mapper.RoleMapper;
import io.github.kevin.codify.mapper.RolePermissionMapper;
import io.github.kevin.codify.mapper.SysMenuMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.mapper.UserRoleMapper;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 启动数据初始化（幂等）。
 *
 * <p>职责（V8 更新）：
 * <ol>
 *   <li>建表兜底：硬编码 {@code CREATE TABLE IF NOT EXISTS} SQL 逐表执行，
 *       含 V8 新增 sys_menu 表 + permission 表 V8 简化结构。</li>
 *   <li>super-admin 角色创建（幂等，查后插）。</li>
 *   <li>admin 用户创建（仅当用户表为空时）。</li>
 *   <li>V8 权限码兜底（menu:* 菜单管理权限码运行时注入）。</li>
 * </ol>
 *
 * <p>V8 移除：V7 ensureV7Permissions（ai:config 等），
 * 权限码初始化完全交由 {@code SQL/init_all.sql} 和本类 ensureV8Permissions。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private static final String DEFAULT_USERNAME = "admin";

    /** 登录用户自助能力；仅授予教师与学生，不包含任何用户/角色/菜单管理权限。 */
    private static final List<String> SELF_SERVICE_PERMISSIONS = List.of(
            "self:profile:view", "self:password:update", "self:dashboard:view",
            "self:progress:view", "self:learning:manage", "self:browser-error:report",
            "self:watermark:view", "self:image:upload", "self:share:access",
            "self:snapshot:manage", "self:help:manage",
            "self:message:view", "self:message:update");

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final PermissionMapper permissionMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final SysMenuMapper sysMenuMapper;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;
    private final io.github.kevin.codify.mapper.EduCourseMapper eduCourseMapper;
    private final io.github.kevin.codify.mapper.EduClassMapper eduClassMapper;
    private final io.github.kevin.codify.mapper.EduEnrollmentMapper eduEnrollmentMapper;
    private final io.github.kevin.codify.mapper.EduTeacherCourseMapper eduTeacherCourseMapper;
    private final io.github.kevin.codify.mapper.EduAssignmentMapper eduAssignmentMapper;
    private final io.github.kevin.codify.workspace.WorkspaceService workspaceService;

    /** 启动数据初始化开关：为 false 时整体跳过。 */
    @Value("${codify.data-init.enabled:true}")
    private boolean dataInitEnabled;

    @Value("${codify.data-init.admin-password:}")
    private String initialAdminPassword;

    @Value("${codify.data-init.demo-enabled:false}")
    private boolean demoDataEnabled;

    @Value("${codify.data-init.teacher-password:}")
    private String demoTeacherPassword;

    @Value("${codify.data-init.student-password:}")
    private String demoStudentPassword;

    @Override
    public void run(ApplicationArguments args) {
        if (!dataInitEnabled) {
            log.info("codify.data-init.enabled=false，跳过启动数据初始化");
            return;
        }

        // ===== 阶段 1：建表兜底（硬编码 SQL，确保 SQL 文件丢失时表结构仍存在）=====
        ensureTablesExist();

        // ===== 阶段 1.5：操作日志 username 列兜底（V9 实体新增字段；旧库缺列会导致查询/写入报错）=====
        ensureOperationLogUsernameColumn();

        LocalDateTime now = LocalDateTime.now();

        // ===== 阶段 2：幂等超级管理员角色创建 =====
        Role superAdmin = roleMapper.selectOne(
                new QueryWrapper<Role>().eq("code", "super-admin"));
        if (superAdmin == null) {
            superAdmin = new Role();
            superAdmin.setName("超级管理员");
            superAdmin.setCode("super-admin");
            superAdmin.setDescription("系统内置超级管理员，拥有全部权限");
            superAdmin.setStatus(1);
            superAdmin.setCreatedAt(now);
            superAdmin.setUpdatedAt(now);
            roleMapper.insert(superAdmin);
            log.info("已创建 super-admin 角色");
        }

        // ===== 阶段 3：仅当用户表为空时创建内置 admin 用户 =====
        if (userMapper.selectCount(new QueryWrapper<User>()) > 0) {
            log.info("用户表非空，跳过 admin 用户创建");
        } else if (initialAdminPassword == null || initialAdminPassword.isBlank()) {
            log.warn("用户表为空且未配置 codify.data-init.admin-password，跳过 admin 用户创建");
        } else {
            User admin = new User();
            admin.setUsername(DEFAULT_USERNAME);
            admin.setNickname("管理员");
            admin.setPasswordEnc(passwordEncoder.encode(initialAdminPassword));
            admin.setStatus(1);
            admin.setLoginFailCount(0);
            admin.setCreatedAt(now);
            admin.setUpdatedAt(now);
            userMapper.insert(admin);

            UserRole ur = new UserRole();
            ur.setUserId(admin.getId());
            ur.setRoleId(superAdmin.getId());
            userRoleMapper.insert(ur);

            log.info("已初始化内置管理员账号：{}", DEFAULT_USERNAME);
        }

        // ===== 阶段 3.5：确保内置 admin 始终绑定 super-admin（幂等自愈）=====
        // 历史库可能出现 admin 只绑定 student 的情况（初始化顺序异常、人工调整、
        // 跨环境数据迁移等），导致权限管理页无数据、管理接口返回 40301。
        // 每次启动补齐缺失绑定，保证远程升级后同样生效；不删除任何已有角色。
        ensureAdminSuperAdminRole(superAdmin);

        // ===== 阶段 4：V8 权限码兜底（menu:* 菜单管理权限码运行时注入）=====
        ensureV8Permissions(superAdmin, now);

        // ===== 阶段 4.5：全量权限码兜底注入（确保所有 @SaCheckPermission 码都存在）=====
        ensureAllPermissionCodes(superAdmin, now);

        // ===== 阶段 5：V1.2 MENU 类型权限兜底 + 菜单组件路径回填 + Dashboard 菜单注入 =====
        ensureMenuSeedData(now);
        ensureMenuPermissions(superAdmin, now);
        // V15：新菜单的 menu:<id> 权限由 ensureMenuPermissions 生成，角色授权必须在其后
        // 再做一次（ensureMenuSeedData 内菜单刚插入时取不到 menu:<id> 会直接 return），
        // 否则非超管角色在首次启动时看不到「文件管理」菜单。该方法幂等，重复调用无副作用。
        grantMenuToRolesWithPermission("/exam/files", "exam:file:list");

        // ===== 阶段 5.5：代码生成菜单节点（系统管理子菜单）=====
        SysMenu codegenModule = sysMenuMapper.selectOne(
                new QueryWrapper<SysMenu>().eq("module_name", "系统管理").eq("parent_id", 0));
        if (codegenModule != null) {
            ensureMenuNode("代码生成", "/system/code-gen", "system/code-gen/index",
                    codegenModule.getId(), 37, now);
        }

        // ===== 阶段 6：水印配置种子数据 =====
        ensureWatermarkConfigSeed();

        // ===== 阶段 7（Sprint 1）：教学角色 / 演示账号 / 演示课程 / 教学菜单 =====
        ensureEduSeed(now);

        ensureCourseActivityMenuStructure(now);

        // ===== 阶段 8：历史工作区默认模板回填课程名 =====
        // 旧版本所有课程共用同一份默认模板，导致不同课程首次进入时预览页面完全一致；
        // 这里仅替换旧版默认文案（不覆盖学生已修改的内容），让存量工作区也能区分课程。
        workspaceService.backfillLegacyTemplateTitles();

        // ===== 阶段 9：历史工作区预览地址对齐当前域名模板 =====
        // preview_domain 是建库时落库的静态值，换域名后旧记录会指向 localhost 等
        // 客户机不可达的地址，导致预览 iframe 空白。
        workspaceService.backfillPreviewDomains();
    }

    /**
     * 水印配置种子数据（幂等）。
     *
     * <p>插入 id=1 的默认配置行（启用、Codify 文案、rgba(0,0,0,0.12) 颜色、16px 字号、
     * 2 行、30° 对角、0.25 不透明度）。已存在则跳过。
     */
    private void ensureWatermarkConfigSeed() {
        try {
            Long count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM sys_watermark_config WHERE id = 1", Long.class);
            if (count == null || count == 0) {
                jdbcTemplate.update("INSERT INTO sys_watermark_config "
                        + "(id, enabled, content, font_color, font_size, `rows`, rotate, global_alpha, "
                        + "created_at, updated_at) "
                        + "VALUES (1, 1, 'Codify', 'rgba(0,0,0,0.12)', '16px', 2, 30, 0.25, NOW(), NOW())");
                log.info("已初始化水印默认配置");
            }
        } catch (Exception e) {
            log.warn("水印默认配置初始化失败: {}", e.getMessage());
        }
    }

    /**
     * 全量权限码兜底注入（幂等）。
     *
     * <p>遍历应用中所有 @SaCheckPermission 和 v-access 使用到的权限码，
     * 逐条检查是否存在，不存在则插入（type=BUTTON），并授权 super-admin。
     * 这解决了「权限码未在 permission 表中登记导致 @SaCheckPermission 返回 403」
     * 以及「v-access 隐藏按钮」的根因。
     */
    private void ensureAllPermissionCodes(Role superAdmin, LocalDateTime now) {
        // 全量权限码清单（覆盖所有 Controller @SaCheckPermission + 前端 v-access）
        List<String> allCodes = new java.util.ArrayList<>(List.of(
                // 菜单管理
                "menu:list", "menu:add", "menu:update", "menu:delete",
                // 权限管理
                "permission:list", "permission:add", "permission:update", "permission:delete", "permission:export",
                // 用户管理
                "user:list", "user:add", "user:update", "user:delete", "user:assign", "user:export",
                // 角色管理
                "role:list", "role:add", "role:update", "role:delete", "role:assign", "role:export",
                // 组织管理
                "organization:list", "organization:add", "organization:update", "organization:delete", "organization:export",
                // 章节管理
                "chapter:list", "chapter:add", "chapter:update", "chapter:delete",
                // 知识点
                "knowledge:list", "knowledge:add", "knowledge:update", "knowledge:delete", "knowledge:export",
                // 学习卡片
                "card:list", "card:add", "card:update", "card:delete", "card:export",
                // 主机管理
                "host:list", "host:add", "host:update", "host:delete", "host:export",
                // 主机组
                "host-group:list", "host-group:add", "host-group:update", "host-group:delete",
                // 快速命令
                "command:list", "command:add", "command:update", "command:delete", "command:export",
                // 命令分组
                "command:group:list", "command:group:add", "command:group:update", "command:group:delete",
                // 考试
                "exam:list", "exam:grade",
                "exam:question:list", "exam:question:add", "exam:question:update",
                "exam:question:delete", "exam:question:online", "exam:question:offline",
                "exam:record:list", "exam:practice",
                // V11 上机考试模块（教师：试卷/批阅/导出；学生：作答/成绩；练习记录改分）
                "exam:paper:list", "exam:paper:manage", "exam:paper:review", "exam:paper:export",
                "exam:take", "exam:result:view", "exam:record:adjust",
                // AI
                "ai:config", "ai:config:save", "ai:grade",
                // 排行榜
                "rank:list", "rank:refresh", "rank:export",
                // 操作日志
                "log:list", "log:delete", "log:export",
                // 终端
                "terminal:create", "ssh:connect",
                // SSH 主机密钥
                "ssh-known-host:list", "ssh-known-host:manage",
                // 水印管理
                "watermark:update",
                // 代码生成
                "codegen:list", "codegen:generate",
                // V15 远程文件管理
                "exam:file:list", "exam:file:upload", "exam:file:download",
                "exam:file:mkdir", "exam:file:rename", "exam:file:delete",
                // Sprint 1 教学组织模型（课程/班级/选课/工作区）
                "edu:course:list", "edu:course:add", "edu:course:edit", "edu:course:remove",
                "edu:class:add", "edu:class:edit", "edu:class:remove",
                "edu:enroll:import", "edu:enroll:remove",
                "edu:course:mine", "edu:workspace:open",
                // Sprint 3/4 作业与提交（FR-04 / FR-05）
                "edu:assignment:list", "edu:assignment:view",
                "edu:assignment:add", "edu:assignment:edit", "edu:assignment:remove",
                "edu:submission:create", "edu:submission:list",
                "edu:submission:grade", "edu:submission:download",
                // G3 小组评分（组内同分，个人可覆盖）
                "edu:submission:grade:group",
                // V20 课程案例模板（教师维护课程首套默认代码）
                "edu:course-template:list", "edu:course-template:add",
                "edu:course-template:update", "edu:course-template:delete",
                // V22 学生分组（课程内建组、成员与组长维护）
                "edu:group:list", "edu:group:add", "edu:group:edit", "edu:group:remove",
                "edu:group:member:add", "edu:group:member:remove",
                // 教师班级视图统计
                "stats:teacher:view"
        ));
        allCodes.addAll(SELF_SERVICE_PERMISSIONS);

        int insertedCount = 0;
        int grantedCount = 0;

        for (String code : allCodes) {
            // 检查权限码是否已存在
            Permission perm = permissionMapper.selectOne(
                    new QueryWrapper<Permission>().eq("code", code));
            if (perm == null) {
                // 插入权限码（menu_id 为 NULL，全局按钮权限无关联菜单）
                perm = new Permission();
                perm.setCode(code);
                perm.setName(code);
                perm.setType("BUTTON");
                perm.setSort(0);
                perm.setStatus(1);
                perm.setCreatedAt(now);
                perm.setUpdatedAt(now);
                permissionMapper.insert(perm);
                insertedCount++;
            }

            // 授权 super-admin（检查是否已授权，避免重复）
            Long rolePermCount = rolePermissionMapper.selectCount(
                    new QueryWrapper<RolePermission>()
                            .eq("role_id", superAdmin.getId())
                            .eq("permission_id", perm.getId()));
            if (rolePermCount == 0) {
                RolePermission rp = new RolePermission();
                rp.setRoleId(superAdmin.getId());
                rp.setPermissionId(perm.getId());
                rolePermissionMapper.insert(rp);
                grantedCount++;
            }
        }

        if (insertedCount > 0 || grantedCount > 0) {
            log.info("全量权限码兜底注入完成：新增 {} 条权限码，授权 {} 条给 super-admin",
                    insertedCount, grantedCount);
        } else {
            log.info("全量权限码已存在且已授权，无需注入");
        }
    }

    /**
     * V1.2 菜单种子数据兜底（幂等）。
     *
     * <p>1. 回填 sys_menu.component 值（前端组件路径，用于 backend 动态路由模式）
     * <p>2. 补全「章节管理」菜单节点（需求3）
     * <p>3. 补全「Dashboard」模块+菜单（backend 模式下 dashboard 路由需从 sys_menu 生成）
     */
    private void ensureMenuSeedData(LocalDateTime now) {
        try {
            // Sprint 6 补全：系统管理模块（用户/角色/权限/操作日志）——全新库首次建种子
            // 与既有库幂等兼容（ensureModule/ensureMenuNode 查后插）。
            Long systemModuleIdSeed = ensureModule("系统管理", "lucide:settings", 40, now);
            ensureMenuNode("用户管理", "/system/user", "system/user/index",
                    systemModuleIdSeed, 10, now);
            ensureMenuNode("角色管理", "/system/role", "system/role/index",
                    systemModuleIdSeed, 20, now);
            ensureMenuNode("权限管理", "/system/permission", "system/permission/index",
                    systemModuleIdSeed, 30, now);
            // 组织管理：用户管理中的「所属组织」依赖该菜单维护组织字典
            ensureMenuNode("组织管理", "/system/organization", "system/organization/index",
                    systemModuleIdSeed, 35, now);
            // 菜单管理（原框架菜单，Sprint 6 建种子时遗漏）
            ensureMenuNode("菜单管理", "/system/menu", "system/menu/index",
                    systemModuleIdSeed, 38, now);
            ensureMenuNode("操作日志", "/system/operation-log", "codify/operation-log/index",
                    systemModuleIdSeed, 40, now);

            // (1) 回填 component 值
            updateMenuComponent("/hosts", "codify/host/list");
            updateMenuComponent("/hosts/quick-command", "codify/quick-command/index");
            updateMenuComponent("/terminal-manage", "codify/terminal-manage/index");
            updateMenuComponent("/exam/questions", "codify/exam-question/index");
            updateMenuComponent("/exam/list", "codify/exam-list/index");
            updateMenuComponent("/exam/records", "codify/exam-record/index");
            updateMenuComponent("/system/user", "system/user/index");
            updateMenuComponent("/system/role", "system/role/index");
            updateMenuComponent("/system/menu", "system/menu/index");
            updateMenuComponent("/system/permission", "system/permission/index");
            updateMenuComponent("/system/organization", "system/organization/index");
            updateMenuComponent("/system/operation-log", "codify/operation-log/index");
            updateMenuComponent("/system/ai-config", "codify/ai-config/index");
            updateMenuComponent("/rank", "system/rank/index");
            updateMenuComponent("/cards", "system/card/index");
            updateMenuComponent("/cards/knowledge-points", "system/knowledge-point/index");
            updateMenuComponent("/chapters", "system/chapter/index");
            // 模块节点 component = BasicLayout
            jdbcTemplate.update("UPDATE sys_menu SET component = 'BasicLayout' "
                    + "WHERE (parent_id IS NULL OR parent_id = 0) AND component IS NULL");

            // (2) 章节管理菜单由后续课程活动结构修整统一挂载到教学管理。

            // (3) 补全 Dashboard 模块+菜单（backend 模式必需）
            Long dashboardModuleId = ensureModule("Dashboard", "lucide:layout-dashboard", 1, now);
            // 修正历史错误图标名：lucide 集合里不存在 dashboard，正确名为 layout-dashboard。
            // ensureModule 只在不存在时插入，不会更新既有记录的 module_icon，故需单独幂等修正。
            jdbcTemplate.update("UPDATE sys_menu SET module_icon = 'lucide:layout-dashboard' "
                    + "WHERE module_name = 'Dashboard' AND parent_id IN (0, NULL) AND menu_path IS NULL");
            ensureMenuNode("工作台", "/dashboard/workspace", "dashboard/workspace/index",
                    dashboardModuleId, 20, now);
            ensureMenuNode("教学统计", "/dashboard/teacher-stats", "codify/teacher-stats/index",
                    dashboardModuleId, 30, now);

            // (4) 补全「水印管理」菜单（系统管理子菜单）
            SysMenu systemModule = sysMenuMapper.selectOne(
                    new QueryWrapper<SysMenu>()
                            .eq("module_name", "系统管理")
                            .eq("parent_id", 0));
            if (systemModule != null) {
                ensureMenuNode("水印管理", "/system/watermark", "system/watermark/index",
                        systemModule.getId(), 36, now);
            }

            // (5) 补全「学习卡片」模块下的「学习」菜单（仅学习功能，复用卡片数据）
            Long cardModuleId = findModuleIdByMenuPath("/cards");
            if (cardModuleId != null) {
                ensureMenuNode("学习", "/cards/study", "system/card/study",
                        cardModuleId, 55, now);
                // 将「学习」菜单授权给拥有 card:list 的角色（super-admin 由 ensureMenuPermissions 兜底）
                grantStudyMenuToCardRoles();
            }

            // (6) 清理 V11 首版错误写入的独立考试模块；当前课程活动结构由后续方法统一修整。
            Long examHomeModuleId = findModuleIdByMenuPath("/exam/questions");
            cleanupV11WrongExamMenus(examHomeModuleId);

            log.info("V1.2 菜单种子数据兜底完成");
        } catch (Exception e) {
            log.warn("V1.2 菜单种子数据兜底失败: {}", e.getMessage());
        }
    }

    /** 回填单个菜单节点的 component 值（仅当 component IS NULL 时）。 */
    private void updateMenuComponent(String menuPath, String component) {
        try {
            jdbcTemplate.update("UPDATE sys_menu SET component = ? "
                    + "WHERE menu_path = ? AND component IS NULL", component, menuPath);
        } catch (Exception e) {
            log.debug("回填 component 失败 [{}]: {}", menuPath, e.getMessage());
        }
    }

    /** 查找模块ID（通过子菜单路径推导模块路径）。 */
    private Long findModuleIdByMenuPath(String childMenuPath) {
        try {
            List<SysMenu> children = sysMenuMapper.selectList(
                    new QueryWrapper<SysMenu>().eq("menu_path", childMenuPath));
            if (!children.isEmpty() && children.get(0).getParentId() != null) {
                return children.get(0).getParentId();
            }
        } catch (Exception e) {
            log.debug("查找模块ID失败 [{}]: {}", childMenuPath, e.getMessage());
        }
        return null;
    }

    /**
     * 将「学习」菜单（/cards/study）的可见权限（menu:&lt;id&gt;）授予所有拥有
     * {@code card:list} 权限的角色（含非 super-admin 的教师/学员角色），
     * 使其在侧边栏看到该菜单。super-admin 由 {@link #ensureMenuPermissions} 统一兜底授权。
     */
    private void grantStudyMenuToCardRoles() {
        try {
            SysMenu studyMenu = sysMenuMapper.selectOne(
                    new QueryWrapper<SysMenu>().eq("menu_path", "/cards/study"));
            if (studyMenu == null) {
                return;
            }
            Permission menuPerm = permissionMapper.selectOne(
                    new QueryWrapper<Permission>().eq("code", "menu:" + studyMenu.getId()));
            if (menuPerm == null) {
                return;
            }
            Permission cardListPerm = permissionMapper.selectOne(
                    new QueryWrapper<Permission>().eq("code", "card:list"));
            if (cardListPerm == null) {
                return;
            }
            List<Object> roleIds = rolePermissionMapper.selectObjs(
                    new QueryWrapper<RolePermission>()
                            .eq("permission_id", cardListPerm.getId())
                            .select("role_id"));
            for (Object roleIdObj : roleIds) {
                Long roleId = ((Number) roleIdObj).longValue();
                Long cnt = rolePermissionMapper.selectCount(
                        new QueryWrapper<RolePermission>()
                                .eq("role_id", roleId)
                                .eq("permission_id", menuPerm.getId()));
                if (cnt == null || cnt == 0) {
                    RolePermission rp = new RolePermission();
                    rp.setRoleId(roleId);
                    rp.setPermissionId(menuPerm.getId());
                    rolePermissionMapper.insert(rp);
                }
            }
        } catch (Exception e) {
            log.debug("授予学习菜单权限失败: {}", e.getMessage());
        }
    }

    /**
     * V11：将指定菜单的可见权限（menu:&lt;id&gt;）授予所有拥有指定权限码的角色。
     *
     * <p>沿用「学习」菜单的授权模式：角色拥有 {@code permCode}（如 {@code exam:paper:list}）
     * 即授权其可见 {@code menuPath} 对应菜单；super-admin 由 {@link #ensureMenuPermissions} 兜底。
     */
    /**
     * 清理 V11 首版错误创建的考试菜单与模块（幂等）：
     * 子菜单 /exam/manage、/exam/take 与独立模块「考试管理」「上机考试」（排除 keepModuleId，
     * 且排除已正确迁移到 /my-exam 的「上机考试」模块）。连带清理 menu:&lt;id&gt; 权限及其角色授权。
     */
    private void cleanupV11WrongExamMenus(Long keepModuleId) {
        try {
            List<Long> wrongModuleIds = jdbcTemplate.queryForList(
                    "SELECT id FROM sys_menu WHERE module_name IN ('考试管理', '上机考试') "
                            + "AND parent_id IS NULL AND menu_path IS NULL "
                            + "AND component = 'BasicLayout' "
                            + "AND (id <> ? OR ? IS NULL) "
                            + "AND NOT EXISTS (SELECT 1 FROM sys_menu c "
                            + "WHERE c.parent_id = sys_menu.id AND c.menu_path = '/my-exam')",
                    Long.class, keepModuleId, keepModuleId);
            for (Long moduleId : wrongModuleIds) {
                if (moduleId == null) {
                    continue;
                }
                List<Long> childIds = jdbcTemplate.queryForList(
                        "SELECT id FROM sys_menu WHERE parent_id = ?", Long.class, moduleId);
                for (Long childId : childIds) {
                    deleteMenuWithPermission(childId);
                }
                deleteMenuWithPermission(moduleId);
            }
        } catch (Exception e) {
            log.warn("清理 V11 旧考试菜单失败: {}", e.getMessage());
        }
    }

    /** 删除单个菜单节点及其 menu:&lt;id&gt; 权限与角色授权关联。 */
    private void deleteMenuWithPermission(Long menuId) {
        if (menuId == null) {
            return;
        }
        try {
            jdbcTemplate.update("DELETE FROM role_permission WHERE permission_id IN "
                    + "(SELECT id FROM permission WHERE code = ?)", "menu:" + menuId);
            jdbcTemplate.update("DELETE FROM permission WHERE code = ?", "menu:" + menuId);
            jdbcTemplate.update("DELETE FROM sys_menu WHERE id = ?", menuId);
        } catch (Exception e) {
            log.debug("删除菜单节点失败 [{}]: {}", menuId, e.getMessage());
        }
    }

    private void grantMenuToRolesWithPermission(String menuPath, String permCode) {
        try {
            SysMenu menu = sysMenuMapper.selectOne(
                    new QueryWrapper<SysMenu>().eq("menu_path", menuPath));
            if (menu == null) {
                return;
            }
            Permission menuPerm = permissionMapper.selectOne(
                    new QueryWrapper<Permission>().eq("code", "menu:" + menu.getId()));
            if (menuPerm == null) {
                return;
            }
            Permission bizPerm = permissionMapper.selectOne(
                    new QueryWrapper<Permission>().eq("code", permCode));
            if (bizPerm == null) {
                return;
            }
            List<Object> roleIds = rolePermissionMapper.selectObjs(
                    new QueryWrapper<RolePermission>()
                            .eq("permission_id", bizPerm.getId())
                            .select("role_id"));
            for (Object roleIdObj : roleIds) {
                Long roleId = ((Number) roleIdObj).longValue();
                Long cnt = rolePermissionMapper.selectCount(
                        new QueryWrapper<RolePermission>()
                                .eq("role_id", roleId)
                                .eq("permission_id", menuPerm.getId()));
                if (cnt == null || cnt == 0) {
                    RolePermission rp = new RolePermission();
                    rp.setRoleId(roleId);
                    rp.setPermissionId(menuPerm.getId());
                    rolePermissionMapper.insert(rp);
                }
            }
        } catch (Exception e) {
            log.debug("授予菜单权限失败 [menuPath={}, permCode={}]: {}", menuPath, permCode, e.getMessage());
        }
    }

    /** 幂等插入菜单节点（按 menu_path 去重）。 */
    private void ensureMenuNode(String menuName, String menuPath, String component,
                                Long parentId, int sort, LocalDateTime now) {
        try {
            Long count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM sys_menu WHERE menu_path = ?",
                    Long.class, menuPath);
            if (count != null && count > 0) {
                return; // 已存在
            }
            jdbcTemplate.update("INSERT INTO sys_menu (module_name, module_icon, menu_name, "
                    + "menu_path, component, parent_id, sort, status, created_at, updated_at) "
                    + "VALUES (NULL, NULL, ?, ?, ?, ?, ?, 1, ?, ?)",
                    menuName, menuPath, component, parentId != null ? parentId : 0,
                    sort, now, now);
        } catch (Exception e) {
            log.debug("插入菜单节点失败 [{}]: {}", menuPath, e.getMessage());
        }
    }

    /** 幂等插入模块节点（按 module_name 去重），返回模块ID。 */
    private Long ensureModule(String moduleName, String moduleIcon, int sort, LocalDateTime now) {
        try {
            SysMenu existing = sysMenuMapper.selectOne(
                    new QueryWrapper<SysMenu>().eq("module_name", moduleName));
            if (existing != null) {
                return existing.getId();
            }
            jdbcTemplate.update("INSERT INTO sys_menu (module_name, module_icon, menu_name, "
                    + "menu_path, component, parent_id, sort, status, created_at, updated_at) "
                    + "VALUES (?, ?, NULL, NULL, 'BasicLayout', 0, ?, 1, ?, ?)",
                    moduleName, moduleIcon, sort, now, now);
            return sysMenuMapper.selectOne(
                    new QueryWrapper<SysMenu>().eq("module_name", moduleName)).getId();
        } catch (Exception e) {
            log.debug("插入模块节点失败 [{}]: {}", moduleName, e.getMessage());
            return null;
        }
    }

    /**
     * 建表兜底：逐表执行 {@code CREATE TABLE IF NOT EXISTS}。
     *
     * <p>V8 新增 sys_menu 表 + permission 表 V8 简化结构。
     * SQL 字符串硬编码于 Java 中（与 init_all.sql 内容一致但独立），
     * 确保即使 SQL 文件丢失，应用启动时表结构仍然存在。
     */
    private void ensureTablesExist() {
        try {
            // host
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS host ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主机ID',"
                    + "name VARCHAR(128) DEFAULT NULL COMMENT '主机名称',"
                    + "ip VARCHAR(64) NOT NULL COMMENT '主机IP',"
                    + "port INT NOT NULL DEFAULT 22 COMMENT 'SSH端口',"
                    + "username VARCHAR(128) NOT NULL COMMENT '登录用户名',"
                    + "auth_type VARCHAR(16) NOT NULL COMMENT '认证方式：PASSWORD/KEY',"
                    + "password_enc VARCHAR(512) DEFAULT NULL COMMENT '加密后的登录密码',"
                    + "private_key_enc TEXT DEFAULT NULL COMMENT '加密后的私钥',"
                    + "passphrase_enc VARCHAR(512) DEFAULT NULL COMMENT '加密后的私钥口令',"
                    + "enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用：1启用 0禁用',"
                    + "group_id BIGINT DEFAULT NULL COMMENT '所属主机分组ID',"
                    + "user_id BIGINT DEFAULT NULL COMMENT '创建者用户ID',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "UNIQUE KEY uk_host_ip_port_user (ip, port, username),"
                    + "KEY idx_host_group (group_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='SSH主机'");

            // user
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS `user` ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '用户ID',"
                    + "username VARCHAR(64) NOT NULL COMMENT '登录用户名',"
                    + "nickname VARCHAR(64) DEFAULT NULL COMMENT '昵称',"
                    + "password_enc VARCHAR(512) DEFAULT NULL COMMENT 'BCrypt加密后的密码',"
                    + "status TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',"
                    + "email VARCHAR(128) DEFAULT NULL COMMENT '邮箱',"
                    + "phone VARCHAR(32) DEFAULT NULL COMMENT '手机号',"
                    + "last_login_time DATETIME DEFAULT NULL COMMENT '最后登录时间',"
                    + "login_fail_count INT DEFAULT 0 COMMENT '连续登录失败次数',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "created_by BIGINT DEFAULT NULL COMMENT '创建人ID',"
                    + "org_id BIGINT DEFAULT NULL COMMENT '所属组织ID',"
                    + "UNIQUE KEY uk_user_username (username)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户'");

            // role
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS role ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '角色ID',"
                    + "name VARCHAR(64) NOT NULL COMMENT '角色名称',"
                    + "code VARCHAR(64) NOT NULL COMMENT '角色编码（唯一）',"
                    + "description VARCHAR(255) DEFAULT NULL COMMENT '角色描述',"
                    + "status TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "UNIQUE KEY uk_role_code (code)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色'");

            // sys_menu（V8 新增：模块→菜单两级自关联树；V1.2 新增 component 列）
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS sys_menu ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '菜单节点ID',"
                    + "module_name VARCHAR(64) NULL COMMENT '模块名称（仅parent_id=0的模块节点填写）',"
                    + "module_icon VARCHAR(64) NULL COMMENT '模块图标组件名',"
                    + "menu_name VARCHAR(64) NULL COMMENT '菜单名称（仅parent_id>0的菜单节点填写）',"
                    + "menu_path VARCHAR(256) NULL COMMENT '菜单路由路径',"
                    + "component VARCHAR(256) NULL COMMENT '前端组件路径(相对views/)',"
                    + "parent_id BIGINT NOT NULL DEFAULT 0 COMMENT '父节点ID，0=根模块',"
                    + "sort INT NOT NULL DEFAULT 0 COMMENT '排序号',"
                    + "status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1=启用，0=禁用',"
                    + "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',"
                    + "INDEX idx_menu_parent (parent_id),"
                    + "INDEX idx_menu_sort (parent_id, sort)"
                    // 外键已移除：parent_id=0 表示根模块，自引用外键与该约定冲突（与 V1 基线一致）
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜单管理'");
            // V1.2 兜底：为已存在的 sys_menu 表补 component 列
            execIgnore("ALTER TABLE sys_menu ADD COLUMN component VARCHAR(256) NULL COMMENT '前端组件路径(相对views/)' AFTER menu_path");

            // permission（V1.2：支持 MENU + BUTTON 类型 + menu_id FK→sys_menu.id）
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS permission ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '权限ID',"
                    + "code VARCHAR(128) NOT NULL COMMENT '权限码（唯一）',"
                    + "name VARCHAR(64) NOT NULL COMMENT '权限名称',"
                    + "type VARCHAR(16) NOT NULL DEFAULT 'BUTTON' COMMENT '权限类型：MENU或BUTTON',"
                    + "menu_id BIGINT NULL DEFAULT NULL COMMENT '所属菜单ID（可为空，全局按钮权限无关联菜单）',"
                    + "sort INT DEFAULT 0 COMMENT '排序',"
                    + "status TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "UNIQUE KEY uk_permission_code (code),"
                    + "INDEX idx_permission_menu (menu_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限（MENU菜单权限+BUTTON按钮权限）'");

            // 兼容已存在的旧表：解除外键约束 + 允许 menu_id 为 NULL（全局按钮权限无关联菜单）
            execIgnore("ALTER TABLE permission DROP FOREIGN KEY fk_permission_menu");
            execIgnore("ALTER TABLE permission MODIFY COLUMN menu_id BIGINT NULL DEFAULT NULL");

            // user_role
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS user_role ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '用户-角色关联ID',"
                    + "user_id BIGINT NOT NULL COMMENT '用户ID',"
                    + "role_id BIGINT NOT NULL COMMENT '角色ID',"
                    + "UNIQUE KEY uk_user_role (user_id, role_id),"
                    + "KEY idx_user_role_role (role_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户-角色关联'");

            // role_permission
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS role_permission ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '角色-权限关联ID',"
                    + "role_id BIGINT NOT NULL COMMENT '角色ID',"
                    + "permission_id BIGINT NOT NULL COMMENT '权限ID',"
                    + "UNIQUE KEY uk_role_perm (role_id, permission_id),"
                    + "KEY idx_rp_perm (permission_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色-权限关联'");

            // practice_session
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS practice_session ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '练习会话ID',"
                    + "user_id BIGINT NOT NULL COMMENT '用户ID',"
                    + "host_id BIGINT DEFAULT NULL COMMENT '关联主机ID',"
                    + "start_time DATETIME NOT NULL COMMENT '开始时间',"
                    + "end_time DATETIME DEFAULT NULL COMMENT '结束时间',"
                    + "duration_sec INT DEFAULT NULL COMMENT '时长（秒）',"
                    + "command_count INT DEFAULT 0 COMMENT '命令数',"
                    + "score INT DEFAULT NULL COMMENT '评分',"
                    + "status VARCHAR(16) NOT NULL COMMENT '状态：ONGOING/SCORED',"
                    + "rule_version VARCHAR(32) DEFAULT NULL COMMENT '评分规则版本',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "KEY idx_ps_user (user_id),"
                    + "KEY idx_ps_host (host_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='练习会话'");

            // practice_command
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS practice_command ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '练习命令ID',"
                    + "session_id BIGINT NOT NULL COMMENT '会话ID',"
                    + "seq INT NOT NULL COMMENT '命令序号',"
                    + "content TEXT DEFAULT NULL COMMENT '命令内容',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "KEY idx_pc_session (session_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='练习命令'");

            // learning_card
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS learning_card ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '学习卡片ID',"
                    + "title VARCHAR(255) NOT NULL COMMENT '标题',"
                    + "content TEXT NOT NULL COMMENT '内容',"
                    + "difficulty VARCHAR(16) NOT NULL COMMENT '难度：EASY/MEDIUM/HARD',"
                    + "tags VARCHAR(512) DEFAULT NULL COMMENT '标签',"
                    + "bg_color VARCHAR(512) DEFAULT NULL COMMENT '背景色(渐变CSS)',"
                    + "status TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',"
                    + "created_by BIGINT DEFAULT NULL COMMENT '创建人ID',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "KEY idx_lc_difficulty (difficulty)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习卡片'");

            // knowledge_point
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS knowledge_point ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '知识点ID',"
                    + "name VARCHAR(128) NOT NULL COMMENT '知识点名称',"
                    + "description VARCHAR(512) DEFAULT NULL COMMENT '描述',"
                    + "category VARCHAR(64) DEFAULT NULL COMMENT '分类',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间'"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识点'");

            // card_knowledge_point
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS card_knowledge_point ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '卡片-知识点关联ID',"
                    + "card_id BIGINT NOT NULL COMMENT '卡片ID',"
                    + "knowledge_point_id BIGINT NOT NULL COMMENT '知识点ID',"
                    + "UNIQUE KEY uk_card_kp (card_id, knowledge_point_id),"
                    + "KEY idx_ckp_kp (knowledge_point_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='卡片-知识点关联'");

            // organization
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS organization ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '组织ID',"
                    + "name VARCHAR(128) NOT NULL COMMENT '组织名称',"
                    + "code VARCHAR(64) NOT NULL COMMENT '组织编码',"
                    + "description VARCHAR(255) DEFAULT NULL COMMENT '组织描述',"
                    + "status TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "UNIQUE KEY uk_org_code (code)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='组织'");

            // quick_command_group
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS quick_command_group ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '快速命令分组ID',"
                    + "user_id BIGINT DEFAULT NULL COMMENT '创建者用户ID',"
                    + "name VARCHAR(128) NOT NULL COMMENT '分组名称',"
                    + "description VARCHAR(255) DEFAULT NULL COMMENT '描述',"
                    + "sort INT DEFAULT NULL COMMENT '排序',"
                    + "status TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "UNIQUE KEY uk_qcg_name (name)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='快速命令分组'");

            // quick_command
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS quick_command ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '快速命令ID',"
                    + "group_id BIGINT NOT NULL COMMENT '所属分组ID',"
                    + "name VARCHAR(128) NOT NULL COMMENT '命令名称',"
                    + "content TEXT NOT NULL COMMENT '命令内容',"
                    + "sort INT DEFAULT NULL COMMENT '排序',"
                    + "status TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "UNIQUE KEY uk_qc_group_name (group_id, name),"
                    + "KEY idx_qc_group (group_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='快速命令'");

            // host_group
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS host_group ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主机分组ID',"
                    + "user_id BIGINT DEFAULT NULL COMMENT '创建者用户ID',"
                    + "name VARCHAR(128) NOT NULL COMMENT '分组名称',"
                    + "description VARCHAR(255) DEFAULT NULL COMMENT '描述',"
                    + "parent_id BIGINT DEFAULT NULL COMMENT '父级分组ID',"
                    + "sort INT DEFAULT NULL COMMENT '排序',"
                    + "status TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "KEY idx_hg_parent (parent_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主机分组'");

            // exam_question（V1.2 新增 chapter_id 列）
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS exam_question ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '题目ID',"
                    + "title TEXT NOT NULL COMMENT '题目要求',"
                    + "reference_answer TEXT NOT NULL COMMENT '参考答案',"
                    + "difficulty VARCHAR(16) NOT NULL COMMENT '难易程度',"
                    + "score INT NOT NULL COMMENT '分值',"
                    + "suggested_duration INT NULL COMMENT '建议练习时长',"
                    + "is_online TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否上线',"
                    + "visible_scope VARCHAR(16) NOT NULL DEFAULT 'PUBLIC' COMMENT '可见范围',"
                    + "recommended_group_id BIGINT NULL COMMENT '推荐快速命令分组ID',"
                    + "chapter_id BIGINT NULL COMMENT '所属章节ID',"
                    + "created_by BIGINT NULL COMMENT '创建人用户ID',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "INDEX idx_eq_online (is_online),"
                    + "INDEX idx_eq_difficulty (difficulty),"
                    + "INDEX idx_eq_chapter (chapter_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上机题目'");
            // V1.2 兜底：为已存在的 exam_question 表补 chapter_id 列
            execIgnore("ALTER TABLE exam_question ADD COLUMN chapter_id BIGINT NULL COMMENT '所属章节ID' AFTER recommended_group_id");
            execIgnore("ALTER TABLE exam_question ADD INDEX idx_eq_chapter (chapter_id)");

            // exam_record
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS exam_record ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '记录ID',"
                    + "question_id BIGINT NOT NULL COMMENT '练习题目ID',"
                    + "user_id BIGINT NOT NULL COMMENT '练习用户ID',"
                    + "host_id BIGINT NOT NULL COMMENT '练习所用主机ID',"
                    + "practice_session_id BIGINT NULL COMMENT '关联的练习会话ID',"
                    + "start_time DATETIME NOT NULL COMMENT '开始时间',"
                    + "end_time DATETIME NULL COMMENT '结束时间',"
                    + "duration_sec INT NULL COMMENT '实际练习时长',"
                    + "score INT NULL COMMENT '得分',"
                    + "score_detail TEXT NULL COMMENT '评分明细',"
                    + "ai_score INT NULL COMMENT 'AI评分得分',"
                    + "ai_score_detail TEXT NULL COMMENT 'AI评分明细',"
                    + "transcript MEDIUMTEXT NULL COMMENT '终端会话记录(命令+输出快照)',"
                    + "submit_screenshot VARCHAR(1024) NULL COMMENT '完成练习提交的截图URL(多个逗号分隔,V14)',"
                    + "submit_output MEDIUMTEXT NULL COMMENT '完成练习提交的命令行结果(V14)',"
                    + "finish_time DATETIME NULL COMMENT '完成练习时间(V14)',"
                    + "status VARCHAR(16) NOT NULL DEFAULT 'IN_PROGRESS' COMMENT '状态',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间',"
                    + "INDEX idx_er_user (user_id),"
                    + "INDEX idx_er_question (question_id),"
                    + "INDEX idx_er_status (status),"
                    + "INDEX idx_er_start_time (start_time)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上机练习记录'");

            // sys_operation_log
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS sys_operation_log ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '日志ID',"
                    + "oper_user VARCHAR(128) NOT NULL COMMENT '操作人用户名',"
                    + "username VARCHAR(128) NULL COMMENT '操作用户名（冗余，V9 新增）',"
                    + "oper_path VARCHAR(255) NOT NULL COMMENT '请求路径',"
                    + "oper_type VARCHAR(32) NOT NULL COMMENT '操作类型',"
                    + "oper_time DATETIME NOT NULL COMMENT '操作时间',"
                    + "oper_ip VARCHAR(64) NULL COMMENT '操作IP',"
                    + "user_agent VARCHAR(512) NULL COMMENT '浏览器User-Agent',"
                    + "request_method VARCHAR(10) NULL COMMENT '请求方法',"
                    + "response_status INT NULL COMMENT 'HTTP响应状态码',"
                    + "duration_ms INT NULL COMMENT '接口执行耗时',"
                    + "oper_param TEXT NULL COMMENT '请求参数摘要',"
                    + "created_at DATETIME NOT NULL COMMENT '记录创建时间',"
                    + "INDEX idx_ol_oper_time (oper_time),"
                    + "INDEX idx_ol_oper_user (oper_user),"
                    + "INDEX idx_ol_oper_type (oper_type),"
                    + "INDEX idx_ol_oper_path (oper_path)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统操作日志'");

            // sys_ai_config
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS sys_ai_config ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '配置ID',"
                    + "provider VARCHAR(64) NOT NULL COMMENT '大模型提供商标识',"
                    + "base_url VARCHAR(512) NOT NULL COMMENT 'API Base URL',"
                    + "api_key_enc VARCHAR(512) NOT NULL COMMENT 'API Key（加密存储）',"
                    + "model_name VARCHAR(128) NOT NULL COMMENT '模型名称',"
                    + "created_at DATETIME NOT NULL COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL COMMENT '更新时间'"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI配置'");

            // sys_watermark_config（单行全局配置）
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS sys_watermark_config ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '配置ID（固定=1，全局单行）',"
                    + "enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用：1启用 0禁用',"
                    + "content VARCHAR(255) NOT NULL DEFAULT 'Codify' COMMENT '水印文本内容',"
                    + "font_color VARCHAR(64) NOT NULL DEFAULT 'rgba(0,0,0,0.12)' COMMENT '文字颜色(rgba)',"
                    + "font_size VARCHAR(16) NOT NULL DEFAULT '16px' COMMENT '字号(带px)',"
                    + "`rows` INT NOT NULL DEFAULT 2 COMMENT '水印行数',"
                    + "rotate INT NOT NULL DEFAULT 30 COMMENT '旋转角度: 0/30/-30/90',"
                    + "global_alpha DECIMAL(3,2) NOT NULL DEFAULT 0.25 COMMENT '不透明度 0-1',"
                    + "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间'"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='水印全局配置（单行）'");

            // exam_question_org
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS exam_question_org ("
                    + "exam_question_id BIGINT NOT NULL,"
                    + "org_id BIGINT NOT NULL,"
                    + "PRIMARY KEY (exam_question_id, org_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");

            // ===== 学习卡片扩展列（章节 / 要求时长）=====
            // 幂等：列已存在时 ALTER 会失败，execIgnore 吞掉异常，不影响后续建表
            execIgnore(
                    "ALTER TABLE learning_card ADD COLUMN chapter_id BIGINT NULL COMMENT '所属章节ID' AFTER status");
            execIgnore(
                    "ALTER TABLE learning_card ADD COLUMN required_duration_sec INT NULL COMMENT '要求学习时长(秒), >=15' AFTER chapter_id");
            execIgnore("ALTER TABLE learning_card ADD INDEX idx_lc_chapter (chapter_id)");
            // V1.3：新增 bg_color 列（背景色渐变CSS）
            // 不使用 AFTER 子句，避免依赖其他列是否存在
            execIgnore(
                    "ALTER TABLE learning_card ADD COLUMN bg_color VARCHAR(512) DEFAULT NULL COMMENT '背景色(渐变CSS)'");

            // ===== chapter 表（扁平有序）=====
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS chapter ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '章节ID',"
                    + "name VARCHAR(128) NOT NULL COMMENT '章节名称',"
                    + "description VARCHAR(512) DEFAULT NULL COMMENT '描述',"
                    + "sort INT NOT NULL DEFAULT 0 COMMENT '排序(升序, 越小越靠前)',"
                    + "status TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',"
                    + "created_by BIGINT DEFAULT NULL COMMENT '创建人ID',"
                    + "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',"
                    + "UNIQUE KEY uk_chapter_name (name),"
                    + "KEY idx_chapter_sort (sort)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习章节(扁平有序)'");

            // ===== learning_record 表（按用户-卡片）=====
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS learning_record ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '学习记录ID',"
                    + "user_id BIGINT NOT NULL COMMENT '用户ID',"
                    + "card_id BIGINT NOT NULL COMMENT '卡片ID',"
                    + "chapter_id BIGINT DEFAULT NULL COMMENT '章节ID(冗余, 便于统计)',"
                    + "status VARCHAR(16) NOT NULL DEFAULT 'LEARNING' COMMENT '状态：LEARNING/DONE',"
                    + "accumulated_duration_sec INT NOT NULL DEFAULT 0 COMMENT '累计学习时长(秒)',"
                    + "required_duration_sec INT NOT NULL DEFAULT 15 COMMENT '要求时长(秒)',"
                    + "started_at DATETIME DEFAULT NULL COMMENT '首次开始时间',"
                    + "completed_at DATETIME DEFAULT NULL COMMENT '完成时间',"
                    + "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',"
                    + "updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',"
                    + "UNIQUE KEY uk_lr_user_card (user_id, card_id),"
                    + "KEY idx_lr_user (user_id),"
                    + "KEY idx_lr_chapter (chapter_id),"
                    + "KEY idx_lr_status (status)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习记录(按用户-卡片)'");

            // ===== V11 上机考试模块：增量列 + 新表（幂等，与 SQL/11_exam_module_migration.sql 一致）=====
            // exam_question 增量列（题库增强 QBK-02/03）
            execIgnore("ALTER TABLE exam_question ADD COLUMN question_type VARCHAR(16) NOT NULL DEFAULT 'HANDS_ON' "
                    + "COMMENT '题目类型：HANDS_ON=上机操作题 OBJECTIVE=客观题' AFTER reference_answer");
            execIgnore("ALTER TABLE exam_question ADD COLUMN objective_content TEXT NULL "
                    + "COMMENT '客观题内容 JSON' AFTER question_type");
            // exam_record 增量列（改分留痕 + 考试作答关联）
            execIgnore("ALTER TABLE exam_record ADD COLUMN manual_score INT NULL "
                    + "COMMENT '教师改分后的最终得分（NULL=未人工干预）' AFTER score");
            execIgnore("ALTER TABLE exam_record ADD COLUMN adjust_comment VARCHAR(512) NULL "
                    + "COMMENT '最近一次改分批注' AFTER manual_score");
            execIgnore("ALTER TABLE exam_record ADD COLUMN exam_answer_id BIGINT NULL "
                    + "COMMENT '考试作答行ID（非考试练习为 NULL）'");
            execIgnore("ALTER TABLE exam_record ADD KEY idx_er_exam_answer (exam_answer_id)");
            // V12：终端会话记录（学生作答命令+输出快照，交卷时上报，教师批阅查看）
            // 不要指定 AFTER 某列：简化版建表脚本(SQL/1create_table.sql)没有 ai_score_detail，
            // 而 execIgnore 会静默吞掉异常，一旦 AFTER 的列不存在，存量库将永远补不上 transcript。
            execIgnore("ALTER TABLE exam_record ADD COLUMN transcript MEDIUMTEXT NULL "
                    + "COMMENT '终端会话记录(命令+输出快照)'");
            // V14：完成练习凭证列（截图URL / 命令行结果 / 完成时间）
            // 铁律：不要指定 AFTER 某列。简化版建表脚本(SQL/1create_table.sql)列更精简，
            // 而 execIgnore 会静默吞掉所有异常，一旦 AFTER 的列不存在，存量库将永远补不上这些列且无日志。
            execIgnore("ALTER TABLE exam_record ADD COLUMN submit_screenshot VARCHAR(1024) NULL "
                    + "COMMENT '完成练习提交的截图URL(多个逗号分隔,V14)'");
            execIgnore("ALTER TABLE exam_record ADD COLUMN submit_output MEDIUMTEXT NULL "
                    + "COMMENT '完成练习提交的命令行结果(V14)'");
            execIgnore("ALTER TABLE exam_record ADD COLUMN finish_time DATETIME NULL "
                    + "COMMENT '完成练习时间(V14)'");
            // V17：代码练习记录与工作区/快照打通（host_id 改为可空：代码练习不占用主机）
            execIgnore("ALTER TABLE exam_record MODIFY COLUMN host_id BIGINT NULL "
                    + "COMMENT '主机ID（SSH 上机练习必填，代码练习为 NULL）'");
            execIgnore("ALTER TABLE exam_record ADD COLUMN workspace_id BIGINT NULL "
                    + "COMMENT '代码练习工作区ID(V17)'");
            execIgnore("ALTER TABLE exam_record ADD KEY idx_er_workspace (workspace_id)");
            execIgnore("ALTER TABLE exam_record ADD COLUMN snapshot_id BIGINT NULL "
                    + "COMMENT '代码练习提交快照ID(V17)'");
            execIgnore("ALTER TABLE exam_record ADD KEY idx_er_snapshot (snapshot_id)");
            execIgnore("ALTER TABLE exam_record ADD COLUMN revoke_time DATETIME NULL "
                    + "COMMENT '学生撤回练习时间(V17)'");

            // exam（考试主表：试卷 + 时间窗口 + 发布，一表两用）
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS exam ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '考试ID',"
                    + "name VARCHAR(128) NOT NULL COMMENT '考试（试卷）名称',"
                    + "description TEXT NULL COMMENT '考试说明',"
                    + "start_time DATETIME NOT NULL COMMENT '考试开始时间',"
                    + "end_time DATETIME NOT NULL COMMENT '考试结束时间',"
                    + "duration_min INT NOT NULL COMMENT '考试时长（分钟）',"
                    + "status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PUBLISHED/WITHDRAWN',"
                    + "total_score INT NOT NULL DEFAULT 0 COMMENT '试卷总分（保存题目时重算）',"
                    + "allow_reconnect TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否允许考试中重复连接主机',"
                    + "created_by BIGINT NULL,"
                    + "created_at DATETIME NOT NULL,"
                    + "updated_at DATETIME NOT NULL,"
                    + "KEY idx_exam_status (status), KEY idx_exam_start (start_time)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上机考试'");

            // exam_question_ref（考试-题目关联：分值 + 快照）
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS exam_question_ref ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY,"
                    + "exam_id BIGINT NOT NULL COMMENT 'FK→exam',"
                    + "question_id BIGINT NOT NULL COMMENT 'FK→exam_question',"
                    + "sort_no INT NOT NULL DEFAULT 0 COMMENT '卷内题号顺序',"
                    + "score INT NOT NULL COMMENT '本题分值',"
                    + "snapshot TEXT NULL COMMENT '组卷时题目快照 JSON',"
                    + "UNIQUE KEY uk_eqr (exam_id, question_id),"
                    + "KEY idx_eqr_exam (exam_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考试-题目关联'");

            // exam_org（考试发布组织范围，扁平多选）
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS exam_org ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY,"
                    + "exam_id BIGINT NOT NULL,"
                    + "org_id BIGINT NOT NULL COMMENT 'FK→organization',"
                    + "UNIQUE KEY uk_exam_org (exam_id, org_id),"
                    + "KEY idx_eo_org (org_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考试发布组织范围'");

            // exam_host（考试可用主机范围；为空 = 学生自选主机并留痕）
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS exam_host ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY,"
                    + "exam_id BIGINT NOT NULL,"
                    + "host_id BIGINT NOT NULL COMMENT 'FK→host',"
                    + "UNIQUE KEY uk_exam_host (exam_id, host_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考试可用主机范围'");

            // exam_session（学生考试作答主记录）
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS exam_session ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY,"
                    + "exam_id BIGINT NOT NULL COMMENT 'FK→exam',"
                    + "user_id BIGINT NOT NULL COMMENT 'FK→user',"
                    + "enter_time DATETIME NOT NULL COMMENT '首次进入时间（计时起点）',"
                    + "deadline DATETIME NOT NULL COMMENT '作答截止 = min(exam.end_time, enter_time + duration_min)',"
                    + "submit_time DATETIME NULL,"
                    + "duration_sec INT NULL COMMENT '实际用时',"
                    + "status VARCHAR(16) NOT NULL DEFAULT 'ENTERED' COMMENT 'ENTERED/SUBMITTED/AUTO_SUBMITTED',"
                    + "total_score INT NULL COMMENT '总分 = 各 exam_answer.final_score 之和',"
                    + "review_status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待批阅/DONE已批阅',"
                    + "review_comment VARCHAR(512) NULL COMMENT '总评语',"
                    + "reviewed_by BIGINT NULL,"
                    + "reviewed_at DATETIME NULL,"
                    + "UNIQUE KEY uk_es (exam_id, user_id),"
                    + "KEY idx_es_user (user_id), KEY idx_es_status (status)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生考试作答记录'");

            // exam_answer（学生逐题作答）
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS exam_answer ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY,"
                    + "session_id BIGINT NOT NULL COMMENT 'FK→exam_session',"
                    + "question_ref_id BIGINT NOT NULL COMMENT 'FK→exam_question_ref',"
                    + "question_type VARCHAR(16) NOT NULL COMMENT '冗余自快照：HANDS_ON/OBJECTIVE',"
                    + "answer_content TEXT NULL COMMENT '客观题作答 JSON：{selectedKeys:[\"A\"]}；上机题为 NULL',"
                    + "auto_score INT NULL COMMENT '自动分（客观题判分 / 上机题建议分）',"
                    + "auto_detail TEXT NULL COMMENT '自动判分明细 JSON',"
                    + "manual_score INT NULL COMMENT '教师批阅分',"
                    + "manual_comment VARCHAR(512) NULL COMMENT '教师评语',"
                    + "final_score INT NULL COMMENT '最终分 = 教师覆盖优先，否则自动分',"
                    + "status VARCHAR(16) NOT NULL DEFAULT 'UNANSWERED' COMMENT 'UNANSWERED/ANSWERED/GRADED',"
                    + "record_id BIGINT NULL COMMENT '上机题关联的 exam_record.id（作答凭证）',"
                    + "answered_hosts TEXT NULL COMMENT '本题连接过的主机ID数组 JSON（留痕）',"
                    + "UNIQUE KEY uk_ea (session_id, question_ref_id),"
                    + "KEY idx_ea_session (session_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生逐题作答'");

            // score_adjust_log（改分留痕：练习与考试批阅共用，append-only）
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS score_adjust_log ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY,"
                    + "target_type VARCHAR(16) NOT NULL COMMENT 'EXAM_RECORD / EXAM_ANSWER',"
                    + "target_id BIGINT NOT NULL,"
                    + "old_score INT NULL,"
                    + "new_score INT NULL,"
                    + "comment VARCHAR(512) NULL,"
                    + "operator_id BIGINT NOT NULL,"
                    + "created_at DATETIME NOT NULL,"
                    + "KEY idx_sal_target (target_type, target_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='改分留痕'");

            log.info("建表兜底检查完成");
        } catch (Exception e) {
            log.warn("建表兜底执行异常（可能已存在或数据库未就绪）: {}", e.getMessage());
        }
    }

    /**
     * 操作日志 {@code username} 列兜底（幂等）。
     *
     * <p>V9 在实体中新增了 username 冗余字段，但历史库（V1-V5 迁移）没有该列，
     * 导致 MyBatis-Plus 查询（Unknown column 'username'）与日志写入同时失败，
     * 前端表现为「操作日志暂无内容」。这里在启动时补齐列，作为 Flyway V6 的兜底。
     */
    private void ensureOperationLogUsernameColumn() {
        try {
            Long count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() "
                            + "AND table_name = 'sys_operation_log' AND column_name = 'username'",
                    Long.class);
            if (count != null && count == 0) {
                jdbcTemplate.execute("ALTER TABLE sys_operation_log "
                        + "ADD COLUMN username VARCHAR(128) NULL COMMENT '操作用户名（冗余，V9 新增）' "
                        + "AFTER oper_user");
                log.info("已补齐 sys_operation_log.username 列");
            }
        } catch (Exception e) {
            log.warn("补齐 sys_operation_log.username 列失败: {}", e.getMessage());
        }
    }

    /**
     * 执行 SQL 但忽略异常。用于幂等的 {@code ALTER}：列/索引已存在时语句会失败，
     * 吞掉异常可避免中断后续建表逻辑（确保全新库与迁移脚本一致）。
     */
    private void execIgnore(String sql) {
        try {
            jdbcTemplate.execute(sql);
        } catch (Exception ignored) {
            // 幂等：列/索引已存在时忽略
        }
    }

    /**
     * V8 权限码兜底注入（幂等）。
     *
     * <p>每次应用启动时检查 V8 菜单管理权限码（menu:list/menu:add/menu:update/menu:delete）
     * 是否已存在，若不存在则 INSERT 并授权 super-admin。保证即使用户
     * 未手动执行 {@code init_all.sql} 或 {@code 8v8_migration.sql}，
     * 重启应用后也能看到「菜单管理」功能。
     *
     * <p>同时兜底确保「权限管理」菜单节点存在于 sys_menu 表（作为 menu:* 权限码的挂载点）。
     */
    private void ensureV8Permissions(Role superAdmin, LocalDateTime now) {
        Permission existing = permissionMapper.selectOne(
                new QueryWrapper<Permission>().eq("code", "menu:list"));
        if (existing != null) {
            log.info("V8 权限码已存在，跳过兜底注入");
            return;
        }
        try {
            // 1. 确保 sys_menu 中「权限管理」菜单节点存在
            SysMenu permMenu = sysMenuMapper.selectOne(
                    new QueryWrapper<SysMenu>().eq("menu_path", "/system/permission"));
            if (permMenu == null) {
                // 确保「系统管理」模块存在
                SysMenu systemModule = sysMenuMapper.selectOne(
                        new QueryWrapper<SysMenu>()
                                .eq("parent_id", 0)
                                .eq("module_name", "系统管理"));
                if (systemModule == null) {
                    systemModule = new SysMenu();
                    systemModule.setModuleName("系统管理");
                    systemModule.setModuleIcon("lucide:settings");
                    systemModule.setParentId(0L);
                    systemModule.setSort(30);
                    systemModule.setStatus(1);
                    systemModule.setCreatedAt(now);
                    systemModule.setUpdatedAt(now);
                    sysMenuMapper.insert(systemModule);
                }

                permMenu = new SysMenu();
                permMenu.setMenuName("权限管理");
                permMenu.setMenuPath("/system/permission");
                permMenu.setParentId(systemModule.getId());
                permMenu.setSort(33);
                permMenu.setStatus(1);
                permMenu.setCreatedAt(now);
                permMenu.setUpdatedAt(now);
                sysMenuMapper.insert(permMenu);
            }

            // 2. 插入 4 个 V8 菜单管理权限码
            List<String> v8Codes = List.of("menu:list", "menu:add", "menu:update", "menu:delete");
            Map<String, Long> ids = new LinkedHashMap<>();
            for (String code : v8Codes) {
                Permission p = new Permission();
                p.setCode(code);
                p.setName(code);
                p.setType("BUTTON");
                p.setMenuId(permMenu.getId());
                p.setSort(0);
                p.setStatus(1);
                p.setCreatedAt(now);
                p.setUpdatedAt(now);
                permissionMapper.insert(p);
                ids.put(code, p.getId());
            }

            // 3. 授权 super-admin
            for (Long permId : ids.values()) {
                RolePermission rp = new RolePermission();
                rp.setRoleId(superAdmin.getId());
                rp.setPermissionId(permId);
                rolePermissionMapper.insert(rp);
            }
            log.info("V8 权限码兜底注入完成，共 {} 条（menu:*）", ids.size());
        } catch (Exception e) {
            log.warn("V8 权限码兜底注入失败（可能已由 init_all.sql 注入）: {}", e.getMessage());
        }
    }

    /**
     * V1.2 MENU 类型权限兜底注入（幂等）。
     *
     * <p>为每个 sys_menu 菜单节点（parent_id>0）插入一条 type='MENU' 的权限记录，
     * 权限码格式 {@code menu:<sys_menu.id>}，并授权 super-admin。
     * 这是「菜单即权限」模型的基础：菜单可见性由用户是否拥有对应 MENU 权限决定。
     */
    private void ensureMenuPermissions(Role superAdmin, LocalDateTime now) {
        try {
            // 查所有菜单节点（parent_id>0）
            List<SysMenu> menuNodes = sysMenuMapper.selectList(
                    new QueryWrapper<SysMenu>().gt("parent_id", 0));
            if (menuNodes.isEmpty()) {
                log.info("sys_menu 无菜单节点，跳过 MENU 权限注入");
                return;
            }

            int inserted = 0;
            for (SysMenu menu : menuNodes) {
                String code = "menu:" + menu.getId();
                // 检查是否已存在
                Permission existing = permissionMapper.selectOne(
                        new QueryWrapper<Permission>().eq("code", code));
                if (existing != null) {
                    continue;
                }
                // 插入 MENU 类型权限
                Permission p = new Permission();
                p.setCode(code);
                p.setName("菜单:" + (menu.getMenuName() != null ? menu.getMenuName() : menu.getId()));
                p.setType("MENU");
                p.setMenuId(menu.getId());
                p.setSort(0);
                p.setStatus(1);
                p.setCreatedAt(now);
                p.setUpdatedAt(now);
                permissionMapper.insert(p);
                inserted++;

                // 授权 super-admin
                RolePermission rp = new RolePermission();
                rp.setRoleId(superAdmin.getId());
                rp.setPermissionId(p.getId());
                rolePermissionMapper.insert(rp);
            }
            if (inserted > 0) {
                log.info("V1.2 MENU 权限兜底注入完成，共 {} 条（menu:<id>）", inserted);
            }
        } catch (Exception e) {
            log.warn("V1.2 MENU 权限兜底注入失败: {}", e.getMessage());
        }
    }

    // ==================== Sprint 1：教学组织模型种子 ====================

    /**
     * 教学种子（幂等）：teacher/student 角色、teacher01/student01 演示账号、
     * 演示课程「Web 前端基础」+ 班级A + 选课/任课关系、教学管理菜单模块。
     *
     * <p>对应 M1 验收「三种角色登录后看到正确菜单与数据范围」：
     * admin / teacher01 / student01 分别代表三类角色。
     */
    private void ensureEduSeed(LocalDateTime now) {
        if (demoDataEnabled && (demoTeacherPassword == null || demoTeacherPassword.isBlank()
                || demoStudentPassword == null || demoStudentPassword.isBlank())) {
            throw new IllegalStateException("启用演示数据时必须配置教师与学生初始密码");
        }
        try {
            TeachingRoles roles = ensureTeachingRoles(now);
            Role teacher = roles.teacher();
            Role student = roles.student();
            // (2) 演示账号（仅用户名不存在时创建，避免覆盖已改密的现网账号）
            if (demoDataEnabled) {
                User teacher01 = ensureUser("teacher01", demoTeacherPassword, "张老师", teacher, now);
            User student01 = ensureUser("student01", demoStudentPassword, "李同学", student, now);

            // (3) 演示课程 + 班级 + 关系（幂等按课程编号）
            io.github.kevin.codify.entity.EduCourse demoCourse = eduCourseMapper.selectOne(
                    new QueryWrapper<io.github.kevin.codify.entity.EduCourse>()
                            .eq("code", "C-DEMO-01"));
            if (demoCourse == null) {
                demoCourse = new io.github.kevin.codify.entity.EduCourse();
                demoCourse.setCode("C-DEMO-01");
                demoCourse.setName("Web 前端基础");
                demoCourse.setDescription("HTML/CSS/JavaScript 入门，含 Vue CDN 模板实验");
                demoCourse.setTerm("2026春");
                demoCourse.setTemplateType(io.github.kevin.codify.entity.EduCourse.TEMPLATE_VUE);
                demoCourse.setStatus(1);
                demoCourse.setCreatedBy(teacher01 != null ? teacher01.getId() : null);
                eduCourseMapper.insert(demoCourse);
                log.info("已创建演示课程 C-DEMO-01 Web 前端基础");
            }
            Long teacher01Id = teacher01 != null ? teacher01.getId() : null;
            Long student01Id = student01 != null ? student01.getId() : null;
            if (teacher01Id != null && eduTeacherCourseMapper.selectCount(
                    new QueryWrapper<io.github.kevin.codify.entity.EduTeacherCourse>()
                            .eq("course_id", demoCourse.getId()).eq("user_id", teacher01Id)) == 0) {
                io.github.kevin.codify.entity.EduTeacherCourse tc =
                        new io.github.kevin.codify.entity.EduTeacherCourse();
                tc.setCourseId(demoCourse.getId());
                tc.setUserId(teacher01Id);
                eduTeacherCourseMapper.insert(tc);
            }
            io.github.kevin.codify.entity.EduClass classA = eduClassMapper.selectOne(
                    new QueryWrapper<io.github.kevin.codify.entity.EduClass>()
                            .eq("course_id", demoCourse.getId()).eq("name", "班级A"));
            if (classA == null) {
                classA = new io.github.kevin.codify.entity.EduClass();
                classA.setCourseId(demoCourse.getId());
                classA.setName("班级A");
                classA.setTerm("2026春");
                eduClassMapper.insert(classA);
            }
            if (student01Id != null && eduEnrollmentMapper.selectCount(
                    new QueryWrapper<io.github.kevin.codify.entity.EduEnrollment>()
                            .eq("course_id", demoCourse.getId()).eq("user_id", student01Id)) == 0) {
                io.github.kevin.codify.entity.EduEnrollment enrollment =
                        new io.github.kevin.codify.entity.EduEnrollment();
                enrollment.setCourseId(demoCourse.getId());
                enrollment.setClassId(classA.getId());
                enrollment.setUserId(student01Id);
                enrollment.setEnrolledAt(now);
                eduEnrollmentMapper.insert(enrollment);
            }

            // (3b) 演示作业（Sprint 4：FR-05-01，供学生提交与教师批改全流程演练）
            io.github.kevin.codify.entity.EduAssignment demoAssignment = eduAssignmentMapper.selectOne(
                    new QueryWrapper<io.github.kevin.codify.entity.EduAssignment>()
                            .eq("course_id", demoCourse.getId()).eq("title", "实验一：Vue 计数器"));
            if (demoAssignment == null) {
                demoAssignment = new io.github.kevin.codify.entity.EduAssignment();
                demoAssignment.setCourseId(demoCourse.getId());
                demoAssignment.setTitle("实验一：Vue 计数器");
                demoAssignment.setDescription("使用 Vue 3 完成计数器页面：点击按钮递增计数，"
                        + "并给数字添加样式。完成后在工作台命令栏选择「提交作业」提交。");
                demoAssignment.setDeadline(now.plusDays(7));
                demoAssignment.setAllowLate(1);
                demoAssignment.setMaxAttempts(3);
                demoAssignment.setStatus(1);
                demoAssignment.setCreatedBy(teacher01Id);
                eduAssignmentMapper.insert(demoAssignment);
                log.info("已创建演示作业：实验一：Vue 计数器（截止 7 天后，允许迟交，最多 3 次）");
            }
            }

            // (4) 教学管理菜单模块：我的课程（学生/教师） + 课程管理（教师）
            Long eduModuleId = ensureModule("教学管理", "lucide:graduation-cap", 3, now);
            ensureMenuNode("我的课程", "/courses", "codify/course/my-courses/index",
                    eduModuleId, 10, now);
            ensureMenuNode("课程管理", "/courses/manage", "codify/course/manage/index",
                    eduModuleId, 20, now);
            // 首次启动时教学菜单晚于 ensureMenuPermissions 执行，这里即时补齐
            // menu:<id> 权限（幂等）后再按权限码授权给 teacher/student，保证首启即可见
            ensureMenuPermissionNow("/courses", now);
            ensureMenuPermissionNow("/courses/manage", now);
            grantMenuToRolesWithPermission("/courses", "edu:course:mine");
            grantMenuToRolesWithPermission("/courses/manage", "edu:course:list");

            // 作业管理菜单由后续课程活动结构修整统一挂载到课程活动。

            // V17：上机练习菜单可见性重授。阶段 5 的菜单授权早于本阶段发放学生 exam:* 权限码，
            // 首启库里学生角色会「有权限码但看不到菜单」，这里在权限码就绪后再跑一次（幂等）。
            grantMenuToRolesWithPermission("/exam/list", "exam:list");
            grantMenuToRolesWithPermission("/exam/records", "exam:record:list");

            // Sprint 5：求助工单（教师按任课范围查看；学生经分享页进入，不在菜单）
            ensureMenuNode("求助工单", "/help-requests", "codify/help/inbox/index",
                    eduModuleId, 30, now);
            ensureMenuPermissionNow("/help-requests", now);
            grantMenuToRolesWithPermission("/help-requests", "edu:course:list");

            ensureMenuPermissionNow("/dashboard/teacher-stats", now);
            grantMenuToRolesWithPermission("/dashboard/teacher-stats", "stats:teacher:view");

            // Sprint 6：平台运维模块（menu:<id> 仅授予 super-admin → 教师学生不可见）
            Long opsModuleId = ensureModule("平台运维", "lucide:activity", 60, now);
            ensureMenuNode("平台监控", "/admin/metrics", "codify/admin/metrics/index",
                    opsModuleId, 10, now);

            // Sprint 6 补全：Dashboard 工作台对所有教学角色可见（内容按角色区分）
            for (String dashPath : List.of("/dashboard/workspace")) {
                SysMenu dashMenu = sysMenuMapper.selectOne(
                        new QueryWrapper<SysMenu>().eq("menu_path", dashPath));
                if (dashMenu == null) {
                    continue;
                }
                Permission dashPerm = permissionMapper.selectOne(
                        new QueryWrapper<Permission>().eq("code", "menu:" + dashMenu.getId()));
                if (dashPerm == null) {
                    continue;
                }
                for (Role dashRole : List.of(teacher, student)) {
                    if (dashRole != null && rolePermissionMapper.selectCount(
                            new QueryWrapper<RolePermission>().eq("role_id", dashRole.getId())
                                    .eq("permission_id", dashPerm.getId())) == 0) {
                        RolePermission rp = new RolePermission();
                        rp.setRoleId(dashRole.getId());
                        rp.setPermissionId(dashPerm.getId());
                        rolePermissionMapper.insert(rp);
                    }
                }
            }

            log.info("教学种子数据初始化完成（teacher/student 角色 + 演示课程 + 教学菜单）");
        } catch (Exception e) {
            // Flyway 未建 edu_* 表的首次兜底启动会走到这里，仅告警不阻断
            log.warn("教学种子数据初始化失败（edu_* 表缺失时属预期）: {}", e.getMessage());
        }
    }

    private void ensureCourseActivityMenuStructure(LocalDateTime now) {
        try {
            Long teachingModuleId = ensureModule("教学管理", "lucide:graduation-cap", 3, now);
            Long activityModuleId = ensureModule("课程活动", "lucide:calendar-check", 4, now);
            if (teachingModuleId == null || activityModuleId == null) {
                log.warn("课程活动菜单结构初始化跳过：教学管理或课程活动模块创建失败");
                return;
            }
            jdbcTemplate.update("UPDATE sys_menu SET module_icon = ?, sort = ?, status = 1, "
                            + "component = 'BasicLayout', updated_at = ? WHERE id = ?",
                    "lucide:graduation-cap", 3, now, teachingModuleId);
            jdbcTemplate.update("UPDATE sys_menu SET module_icon = ?, sort = ?, status = 1, "
                            + "component = 'BasicLayout', updated_at = ? WHERE id = ?",
                    "lucide:calendar-check", 4, now, activityModuleId);

            ensureMenuNode("章节管理", "/chapters", "system/chapter/index",
                    teachingModuleId, 25, now);
            moveMenuNode("/chapters", teachingModuleId, 25, now);

            ensureMenuNode("学生分组", "/student-groups", "codify/group/manage/index",
                    activityModuleId, 5, now);
            ensureMenuNode("作业管理", "/assignments/manage", "codify/assignment/manage/index",
                    activityModuleId, 10, now);
            ensureMenuNode("课程案例模板", "/course-templates", "codify/course_template/index",
                    activityModuleId, 15, now);
            ensureMenuNode("上机题目管理", "/exam/questions", "codify/exam-question/index",
                    activityModuleId, 20, now);
            ensureMenuNode("上机练习", "/exam/list", "codify/exam-list/index",
                    activityModuleId, 30, now);
            ensureMenuNode("上机考试", "/my-exam", "codify/exam-take/index",
                    activityModuleId, 40, now);
            ensureMenuNode("练习记录", "/exam/records", "codify/exam-record/index",
                    activityModuleId, 50, now);
            ensureMenuNode("上机任务统计", "/exam/statistics", "codify/exam-statistics/index",
                    activityModuleId, 60, now);
            ensureMenuNode("考试管理", "/exam/manage", "codify/exam-manage/index",
                    activityModuleId, 70, now);
            ensureMenuNode("文件管理", "/exam/files", "codify/exam-files/index",
                    activityModuleId, 80, now);

            moveMenuNode("/student-groups", activityModuleId, 5, now);
            moveMenuNode("/assignments/manage", activityModuleId, 10, now);
            moveMenuNode("/course-templates", activityModuleId, 15, now);
            moveMenuNode("/exam/questions", activityModuleId, 20, now);
            moveMenuNode("/exam/list", activityModuleId, 30, now);
            moveMenuNode("/my-exam", activityModuleId, 40, now);
            moveMenuNode("/exam/records", activityModuleId, 50, now);
            moveMenuNode("/exam/statistics", activityModuleId, 60, now);
            moveMenuNode("/exam/manage", activityModuleId, 70, now);
            moveMenuNode("/exam/files", activityModuleId, 80, now);

            cleanupEmptyLegacyMenuModules();

            for (String menuPath : List.of("/chapters", "/student-groups", "/assignments/manage",
                    "/course-templates",
                    "/exam/questions",
                    "/exam/list", "/my-exam", "/exam/records", "/exam/statistics",
                    "/exam/manage", "/exam/files")) {
                ensureMenuPermissionNow(menuPath, now);
            }
            grantMenuToRolesWithPermission("/chapters", "chapter:list");
            grantMenuToRolesWithPermission("/student-groups", "edu:group:list");
            grantMenuToRolesWithPermission("/assignments/manage", "edu:assignment:list");
            grantMenuToRolesWithPermission("/course-templates", "edu:course-template:list");
            grantMenuToRolesWithPermission("/exam/questions", "exam:question:list");
            grantMenuToRolesWithPermission("/exam/list", "exam:list");
            grantMenuToRolesWithPermission("/my-exam", "exam:take");
            grantMenuToRolesWithPermission("/exam/records", "exam:record:list");
            grantMenuToRolesWithPermission("/exam/statistics", "exam:record:list");
            grantMenuToRolesWithPermission("/exam/manage", "exam:paper:list");
            grantMenuToRolesWithPermission("/exam/files", "exam:file:list");
        } catch (Exception e) {
            log.warn("课程活动菜单结构初始化失败: {}", e.getMessage());
        }
    }

    private void moveMenuNode(String menuPath, Long parentId, int sort, LocalDateTime now) {
        jdbcTemplate.update("UPDATE sys_menu SET parent_id = ?, sort = ?, status = 1, updated_at = ? "
                + "WHERE menu_path = ?", parentId, sort, now, menuPath);
    }

    private void cleanupEmptyLegacyMenuModules() {
        List<Long> moduleIds = jdbcTemplate.queryForList(
                "SELECT id FROM sys_menu WHERE module_name IN "
                        + "('章节管理', '作业管理', '上机练习', '考试管理', '上机考试') "
                        + "AND (parent_id IS NULL OR parent_id = 0)",
                Long.class);
        for (Long moduleId : moduleIds) {
            Long childCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM sys_menu WHERE parent_id = ?", Long.class, moduleId);
            if (childCount == null || childCount == 0) {
                deleteMenuWithPermission(moduleId);
            }
        }
    }

    private record TeachingRoles(Role teacher, Role student) {
    }

    private TeachingRoles ensureTeachingRoles(LocalDateTime now) {
        try {
            Role teacher = ensureRole("teacher", "教师", "任课教师：管理课程班级与选课名单", now);
            Role student = ensureRole("student", "学生", "选课学生：在线编辑、提交作业、发起求助", now);
            for (String code : List.of("edu:course:list", "edu:course:add", "edu:course:edit",
                    "edu:course:remove", "edu:class:add", "edu:class:edit", "edu:class:remove",
                    "edu:enroll:import", "edu:enroll:remove",
                    "edu:course:mine", "edu:workspace:open",
                    "edu:assignment:list", "edu:assignment:add", "edu:assignment:edit",
                    "edu:assignment:remove",
                    "edu:submission:list", "edu:submission:grade", "edu:submission:download",
                    "edu:submission:grade:group",
                    "edu:course-template:list", "edu:course-template:add",
                    "edu:course-template:update", "edu:course-template:delete",
                    "edu:group:list", "edu:group:add", "edu:group:edit", "edu:group:remove",
                    "edu:group:member:add", "edu:group:member:remove",
                    "stats:teacher:view")) {
                grantPermissionToRole(teacher, code, now);
            }
            for (String code : SELF_SERVICE_PERMISSIONS) {
                grantPermissionToRole(teacher, code, now);
                grantPermissionToRole(student, code, now);
            }
            grantPermissionToRole(student, "edu:course:mine", now);
            grantPermissionToRole(student, "edu:workspace:open", now);
            grantPermissionToRole(student, "edu:assignment:view", now);
            grantPermissionToRole(student, "edu:submission:create", now);
            // V17 代码练习链路：题目/章节浏览（exam:list）+ 进入练习（exam:practice）
            // + 上机考试作答与本人成绩（exam:take / exam:result:view）
            // + 练习记录自助查看/撤回/删除（exam:record:list）。不下发 exam:question:list，
            // 学生端题目视图经 /{id}/practice 只读接口，参考答案与客观题选项已在服务端剥离。
            grantPermissionToRole(student, "exam:list", now);
            grantPermissionToRole(student, "exam:practice", now);
            grantPermissionToRole(student, "exam:take", now);
            grantPermissionToRole(student, "exam:result:view", now);
            grantPermissionToRole(student, "exam:record:list", now);
            return new TeachingRoles(teacher, student);
        } catch (Exception e) {
            log.warn("教学角色初始化失败: {}", e.getMessage());
            return new TeachingRoles(null, null);
        }
    }

    /**
     * 幂等确保内置 admin 用户绑定 super-admin 角色。
     *
     * <p>只补缺失的绑定，不改动已有角色关系（teacher/student 等），
     * 因此不会影响人工授权的自定义角色，也不会重复插入。
     */
    private void ensureAdminSuperAdminRole(Role superAdmin) {
        if (superAdmin == null) {
            return;
        }
        User admin = userMapper.selectOne(
                new QueryWrapper<User>().eq("username", DEFAULT_USERNAME));
        if (admin == null) {
            return;
        }
        Long count = userRoleMapper.selectCount(new QueryWrapper<UserRole>()
                .eq("user_id", admin.getId()).eq("role_id", superAdmin.getId()));
        if (count == 0) {
            UserRole ur = new UserRole();
            ur.setUserId(admin.getId());
            ur.setRoleId(superAdmin.getId());
            userRoleMapper.insert(ur);
            log.info("已为内置管理员 {} 补齐 super-admin 角色绑定", DEFAULT_USERNAME);
        }
    }

    /** 幂等创建角色，返回已存在或新建的角色。 */
    private Role ensureRole(String code, String name, String description, LocalDateTime now) {
        Role existing = roleMapper.selectOne(new QueryWrapper<Role>().eq("code", code));
        if (existing != null) {
            return existing;
        }
        Role role = new Role();
        role.setCode(code);
        role.setName(name);
        role.setDescription(description);
        role.setStatus(1);
        role.setCreatedAt(now);
        role.setUpdatedAt(now);
        roleMapper.insert(role);
        log.info("已创建角色: {} ({})", name, code);
        return role;
    }

    /** 幂等创建演示用户并绑定角色，返回已存在或新建的用户。 */
    private User ensureUser(String username, String rawPassword, String nickname,
                            Role role, LocalDateTime now) {
        User existing = userMapper.selectOne(new QueryWrapper<User>().eq("username", username));
        if (existing != null) {
            return existing;
        }
        User user = new User();
        user.setUsername(username);
        user.setNickname(nickname);
        user.setPasswordEnc(passwordEncoder.encode(rawPassword));
        user.setStatus(1);
        user.setLoginFailCount(0);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);
        if (role != null) {
            UserRole ur = new UserRole();
            ur.setUserId(user.getId());
            ur.setRoleId(role.getId());
            userRoleMapper.insert(ur);
        }
        log.info("已创建演示账号: {}（角色 {}）", username, role != null ? role.getCode() : "-");
        return user;
    }

    /** 为角色追加权限码授权（幂等）。 */
    private void grantPermissionToRole(Role role, String code, LocalDateTime now) {
        try {
            Permission perm = permissionMapper.selectOne(
                    new QueryWrapper<Permission>().eq("code", code));
            if (perm == null || role == null) {
                return;
            }
            Long count = rolePermissionMapper.selectCount(new QueryWrapper<RolePermission>()
                    .eq("role_id", role.getId()).eq("permission_id", perm.getId()));
            if (count == 0) {
                RolePermission rp = new RolePermission();
                rp.setRoleId(role.getId());
                rp.setPermissionId(perm.getId());
                rolePermissionMapper.insert(rp);
            }
        } catch (Exception e) {
            log.debug("授权权限码失败 [role={}, code={}]: {}", role, code, e.getMessage());
        }
    }

    /**
     * 立即为指定菜单补齐 {@code menu:<id>} 权限码并授权 super-admin（幂等）。
     *
     * <p>阶段 7 新插入的教学菜单晚于 ensureMenuPermissions（阶段 5），若不在
     * 此处补齐，menu:<id> 权限缺失会导致 grantMenuToRolesWithPermission 空转，
     * teacher/student 首次启动看不到菜单。
     */
    private void ensureMenuPermissionNow(String menuPath, LocalDateTime now) {
        try {
            SysMenu menu = sysMenuMapper.selectOne(
                    new QueryWrapper<SysMenu>().eq("menu_path", menuPath));
            if (menu == null) {
                return;
            }
            String code = "menu:" + menu.getId();
            Permission perm = permissionMapper.selectOne(
                    new QueryWrapper<Permission>().eq("code", code));
            if (perm == null) {
                perm = new Permission();
                perm.setCode(code);
                perm.setName("菜单:" + (menu.getMenuName() != null ? menu.getMenuName() : menu.getId()));
                perm.setType("MENU");
                perm.setMenuId(menu.getId());
                perm.setSort(0);
                perm.setStatus(1);
                perm.setCreatedAt(now);
                perm.setUpdatedAt(now);
                permissionMapper.insert(perm);
            }
            Role superAdmin = roleMapper.selectOne(
                    new QueryWrapper<Role>().eq("code", "super-admin"));
            if (superAdmin != null) {
                Long count = rolePermissionMapper.selectCount(new QueryWrapper<RolePermission>()
                        .eq("role_id", superAdmin.getId()).eq("permission_id", perm.getId()));
                if (count == 0) {
                    RolePermission rp = new RolePermission();
                    rp.setRoleId(superAdmin.getId());
                    rp.setPermissionId(perm.getId());
                    rolePermissionMapper.insert(rp);
                }
            }
        } catch (Exception e) {
            log.warn("补齐菜单权限失败 [{}]: {}", menuPath, e.getMessage());
        }
    }
}
