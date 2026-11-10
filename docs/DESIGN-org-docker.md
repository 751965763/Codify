# 架构设计 + 任务分解：组织管理 + 首页改造 + SQL 迁移与种子 + Docker 容器化

> 文档类型：系统架构设计（System Design）+ 任务分解（Task Decomposition）
> 编写人：高见远（Architect / Bob）
> 适用范围：ShellForge SSH 实训平台
> 对应 PRD：`docs/PRD-org-docker.md`
> 技术栈：**Spring Boot 4.1.0 / Java 26（Maven）** + **vue-vben-admin 5.7（apps/web-antd，ant-design-vue + Pinia + @vben/request）**，沿用既有，不替换。

---

## 1. 实现方案 + 框架选型

### 1.1 技术栈确认

| 层 | 选型 | 说明 |
|---|---|---|
| 后端 | Spring Boot 4.1.0 / Java 26（Maven，包 `io.github.kevin.shellforge`） | 沿用；组件扫描自根包，新增类无需额外配置 |
| 持久层 | MyBatis-Plus 3.5.17 + MySQL 8 | `BaseMapper` 已提供 `selectCount/selectPage/insert/updateById` 等，组织 CRUD 与统计 count 直接复用，**无需新增依赖** |
| 鉴权 | Sa-Token 1.45.0（JWT，`token-prefix: Bearer`） | 拦截器挂在 `/api/**`（`checkLogin()`），白名单已含 `/api/menu`、`/error`；写接口用 `@SaCheckPermission` 注解 |
| 密码 | spring-security-crypto（BCrypt），Bean 定义于 `SecurityConfig` | 用户/组织/种子密码复用同一实例 |
| 前端 | vue-vben-admin 5.7（app `web-antd`），`pnpm build:antd` 产物 `frontend/apps/web-antd/dist` | 路由 `import.meta.glob` 自动注册；侧边栏动态来自 `GET /api/menu` |
| 构建 | 多阶段 Dockerfile（node:22 构建前端 → temurin:26 打包 jar → temurin:26-jre 运行） | 前端 dist 拷入 `src/main/resources/static` 后 `./mvnw package` 打进 jar |

### 1.2 关键技术难点与决策

1. **组织领域模型补位**：无 `organization` 表、`user` 无 `org_id`。新增 `organization` 表（单级扁平，不做父子树，见 §6 决策 6）+ `user.org_id`（**允许 NULL**，软关联 `organization.id`，代码层做存在性校验，不加强制外键，避免级联问题，见 PRD §6 决策 3）。
2. **首页真实数据看板**：新增 `DashboardController` 聚合各 Mapper 的 `selectCount` 与 `PracticeService.rankList().subList(0,5)`；权限按团队负责人拍板——**仅需登录（`/api/**` 拦截器已 `checkLogin()`），不加额外权限码**（PRD §6 决策 1）。
3. **SQL 单一可信来源**：采用 **方案 A**（PRD §5 推荐，团队负责人确认）——`DataInitializer` 作为运行时种子唯一来源并最小化扩展（新增 `organization:*` 按钮码 + `menu:system:organization` 菜单）；`1create_table.sql` 挂 Docker MySQL 初始化目录建表；`2insert.sql` 作为**可读备份/迁移脚本（幂等 INSERT IGNORE）**，不进入 Docker 自动初始化路径（PRD §6 决策 2）。
4. **SPA 刷新 404**：Spring Boot 直接托管 `static` 时无历史路由回退。新增 `web/controller/UiForwardController`，对"非 `/api`、非 `/ws`、无文件后缀"的未命中路径 `forward:/index.html`（详见 §4.3 / §5.3）。
5. **Docker 多阶段链路**：`前端 build → 拷 dist 进 src/main/resources/static → ./mvnw package 打进 jar → JRE 运行`；`compose.yaml` 重写含 `mysql`（挂 `1create_table.sql`）+ `app`（构建自 Dockerfile，`depends_on: mysql: condition: service_healthy`）。
6. **Java 26 运行镜像**：Dockerfile 用 `ARG JAVA_VERSION=26`，构建/运行分别 `eclipse-temurin:${JAVA_VERSION}-jdk` / `-jre`。**若 26 镜像未发布，回退 `JAVA_VERSION=25`（构建与运行必须同版本，否则 UnsupportedClassVersionError）**（PRD §6 决策 5）。

### 1.3 默认落地页（重要更正）

> 团队负责人假设默认落地页为 analytics/workspace；**经核对代码，`frontend/apps/web-antd/src/preferences.ts` 实际为 `defaultHomePath: '/hosts'`**（当前登录后默认落在"主机管理"）。
> 为满足 PRD 用户故事"打开首页即见真实数据看板"，本设计**建议将 `defaultHomePath` 改为 `/dashboard/analytics`**，使看板成为登录落地页；`analytics` 为主改对象（接入真实数据），`workspace` 清理推广信息（PRD §6 决策 4）。**此点列为待确认（§8-1），请团队负责人最终确认是否切换默认落地页。**

---

## 2. 文件清单（本次新增 / 修改，相对项目根）

### 2.1 后端（包根 `src/main/java/io/github/kevin/shellforge/`）

| 动作 | 相对路径 | 说明 |
|---|---|---|
| 修改 | `entity/User.java` | 新增 `orgId` 字段（`@TableField("org_id")`） |
| 新增 | `entity/Organization.java` | 组织实体 |
| 新增 | `mapper/OrganizationMapper.java` | `extends BaseMapper<Organization>` |
| 新增 | `service/OrganizationService.java` | 组织服务接口 |
| 新增 | `service/impl/OrganizationServiceImpl.java` | 实现（分页/列表/增改/删保护/用户数） |
| 修改 | `service/UserService.java` | 接口方法签名补充 `orgId`（`create/update` 入参已含） |
| 修改 | `service/impl/UserServiceImpl.java` | `create/update` 透传 `orgId`；`toDTO` 回显 `orgId` |
| 新增 | `service/DashboardService.java` | 看板聚合接口 |
| 新增 | `service/impl/DashboardServiceImpl.java` | 实现（多 Mapper count + rankTop） |
| 新增 | `web/controller/OrganizationController.java` | `GET/POST/PUT/DELETE /api/organizations` |
| 新增 | `web/controller/DashboardController.java` | `GET /api/dashboard/stats` |
| 新增 | `web/controller/UiForwardController.java` | SPA 回退（`forward:/index.html`） |
| 新增 | `web/dto/OrganizationDTO.java` | 含 `userCount` |
| 新增 | `web/dto/OrganizationCreateRequest.java` | 创建请求 |
| 新增 | `web/dto/OrganizationUpdateRequest.java` | 更新请求（部分更新） |
| 修改 | `web/dto/UserDTO.java` | 新增 `orgId` |
| 修改 | `web/dto/UserCreateRequest.java` | 新增 `orgId` |
| 修改 | `web/dto/UserUpdateRequest.java` | 新增 `orgId` |
| 修改 | `startup/DataInitializer.java` | 扩展组织权限码 + 菜单；`shellforge.data-init.enabled` 开关 |

### 2.2 资源 / SQL

| 动作 | 相对路径 | 说明 |
|---|---|---|
| 删除 | `src/main/resources/schema.sql` | 迁为 `SQL/1create_table.sql`（PRD §3 需求③ P1） |
| 修改 | `src/main/resources/application.yml` | 新增 `shellforge.data-init.enabled: true` |
| 新增 | `SQL/1create_table.sql` | 由 schema.sql 迁移 + 全表/全字段 COMMENT + `organization` 建表 + `user.org_id` |
| 新增 | `SQL/2insert.sql` | 幂等种子（权限/菜单/角色/管理员），方案 A 下仅作备份 |
| 删除(可选) | `SQL/CREATE.sql` | 当前为空占位文件，可删除避免混淆 |

### 2.3 前端（`frontend/apps/web-antd/src/`）

| 动作 | 相对路径 | 说明 |
|---|---|---|
| 新增 | `api/system/organization.ts` | 组织 CRUD API（仿 `api/system/user.ts`） |
| 新增 | `api/dashboard.ts` | `getDashboardStats()` |
| 新增 | `views/system/organization/index.vue` | 组织管理页（仿 `views/system/user/index.vue`） |
| 修改 | `views/dashboard/analytics/index.vue` | 重写为真实数据看板（统计卡 + 排名 Top5） |
| 修改 | `views/dashboard/workspace/index.vue` | 清除 `projectItems`/`trendItems`/`demos` 推广项 |
| 修改(可选) | `views/dashboard/analytics/analytics-*.vue` | 若重写后不再引用可删除 |
| 修改 | `router/routes/modules/system.ts` | 在 `System` 下加 `organization` 子路由 |
| 修改 | `views/system/user/index.vue` | 新增/编辑弹窗加"所属组织"下拉（P1） |
| 修改 | `preferences.ts` | `defaultHomePath: '/hosts'` → `'/dashboard/analytics'`（见 §1.3，待确认） |

### 2.4 Docker / 根

| 动作 | 相对路径 | 说明 |
|---|---|---|
| 新增 | `Dockerfile` | 多阶段（前端 → 后端 → 运行） |
| 重写 | `compose.yaml` | `mysql` + `app` 服务 |
| 新增 | `.dockerignore` | 排除 node_modules/target/.git/前端 dist 等 |
| 新增(可选) | `README.md` 或 `docs/deploy.md` | 一键启动说明 |

---

## 3. 数据结构与接口（ER + 类图）

### 3.1 表结构（关键 DDL 片段）

`user` 表新增列（`1create_table.sql` 中 `CREATE TABLE` 内直接加入，软关联 `organization.id`，**不加外键约束**）：

```sql
org_id BIGINT DEFAULT NULL COMMENT '所属组织ID（软关联 organization.id，允许为空）',
```

`organization` 表（`1create_table.sql` 新增）：

```sql
CREATE TABLE IF NOT EXISTS organization (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '组织ID',
  name        VARCHAR(128) NOT NULL COMMENT '组织名称',
  code        VARCHAR(64)  NOT NULL COMMENT '组织编码（唯一）',
  description VARCHAR(255) DEFAULT NULL COMMENT '组织描述',
  status      TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
  created_at  DATETIME     NOT NULL COMMENT '创建时间',
  updated_at  DATETIME     NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_org_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='组织';
```

> 其余 11 张表沿用 `schema.sql`，但**每张表与每个字段补充 MySQL `COMMENT`**（建库名 `shellforge`、字符集 `utf8mb4`，文件头注释更新）。完整 DDL 见 `SQL/1create_table.sql`。

### 3.2 类图（Mermaid）

```mermaid
classDiagram
    class User {
        +Long id
        +String username
        +String nickname
        +String passwordEnc
        +Integer status
        +String email
        +String phone
        +LocalDateTime lastLoginTime
        +Integer loginFailCount
        +Long createdBy
        +LocalDateTime createdAt
        +LocalDateTime updatedAt
        +Long orgId
    }
    class Organization {
        +Long id
        +String name
        +String code
        +String description
        +Integer status
        +LocalDateTime createdAt
        +LocalDateTime updatedAt
    }
    class OrganizationDTO {
        +Long id
        +String name
        +String code
        +String description
        +Integer status
        +Long userCount
        +LocalDateTime createdAt
        +LocalDateTime updatedAt
    }
    class OrganizationCreateRequest {
        +String name
        +String code
        +String description
        +Integer status
    }
    class OrganizationUpdateRequest {
        +String name
        +String code
        +String description
        +Integer status
    }
    class DashboardStatsVO {
        +Long hostTotal
        +Long practiceSessionTotal
        +List~RankVO~ rankTop
        +Long learningCardTotal
        +Long organizationTotal
    }
    class RankVO {
        +Long userId
        +String username
        +Long sessionCount
        +Long totalScore
        +Integer rank
    }
    class OrganizationMapper {
        <<Mapper>>
    }
    class OrganizationService {
        <<interface>>
        +IPage~OrganizationDTO~ page(keyword, current, size)
        +List~OrganizationDTO~ list()
        +OrganizationDTO get(id)
        +OrganizationDTO create(req)
        +OrganizationDTO update(id, req)
        +void delete(id)
    }
    class OrganizationServiceImpl {
        -OrganizationMapper organizationMapper
        -UserMapper userMapper
        +IPage~OrganizationDTO~ page(...)
        +List~OrganizationDTO~ list()
        +OrganizationDTO get(id)
        +OrganizationDTO create(req)
        +OrganizationDTO update(id, req)
        +void delete(id)
    }
    class OrganizationController {
        -OrganizationService organizationService
        +R~IPage~ list()
        +R~List~ all()
        +R~OrganizationDTO~ create(req)
        +R~OrganizationDTO~ update(id, req)
        +R~Void~ delete(id)
    }
    class DashboardService {
        <<interface>>
        +DashboardStatsVO stats()
    }
    class DashboardServiceImpl {
        -HostMapper hostMapper
        -PracticeSessionMapper practiceSessionMapper
        -LearningCardMapper learningCardMapper
        -OrganizationMapper organizationMapper
        -PracticeService practiceService
        +DashboardStatsVO stats()
    }
    class DashboardController {
        -DashboardService dashboardService
        +R~DashboardStatsVO~ stats()
    }
    class UiForwardController {
        +String forward(HttpServletRequest)
    }
    class DataInitializer {
        +void run(ApplicationArguments)
    }

    User "0..1" --> "0..1" Organization : orgId 软关联
    Organization "1" *-- "0..*" User : 包含
    OrganizationServiceImpl ..|> OrganizationService
    OrganizationController --> OrganizationService
    OrganizationServiceImpl --> OrganizationMapper
    OrganizationServiceImpl --> UserMapper
    DashboardServiceImpl ..|> DashboardService
    DashboardController --> DashboardService
    DashboardServiceImpl --> HostMapper
    DashboardServiceImpl --> PracticeSessionMapper
    DashboardServiceImpl --> LearningCardMapper
    DashboardServiceImpl --> OrganizationMapper
    DashboardServiceImpl --> PracticeService
    DashboardStatsVO *-- RankVO
    OrganizationController ..> OrganizationDTO : 返回
    OrganizationController ..> OrganizationCreateRequest : 入参
    OrganizationController ..> OrganizationUpdateRequest : 入参
```

### 3.3 关键接口签名

**OrganizationController**（`web/controller/OrganizationController.java`）

```java
@RestController
@RequestMapping("/api/organizations")
@RequiredArgsConstructor
public class OrganizationController {
    private final OrganizationService organizationService;

    @SaCheckPermission("organization:list")
    @GetMapping
    public R<IPage<OrganizationDTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size);

    @SaCheckPermission("organization:list")
    @GetMapping("/all")
    public R<List<OrganizationDTO>> all();          // 用户表单下拉用

    @SaCheckPermission("organization:add")
    @PostMapping
    public R<OrganizationDTO> create(@Valid @RequestBody OrganizationCreateRequest request);

    @SaCheckPermission("organization:update")
    @PutMapping("/{id}")
    public R<OrganizationDTO> update(@PathVariable Long id, @Valid @RequestBody OrganizationUpdateRequest request);

    @SaCheckPermission("organization:delete")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id);   // 删除前校验归属用户
}
```

**DashboardController**（`web/controller/DashboardController.java`，仅登录，无额外权限码）

```java
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {
    private final DashboardService dashboardService;

    @GetMapping("/stats")
    public R<DashboardStatsVO> stats();
}
```

**DashboardStatsVO** / **DashboardServiceImpl.stats()**

```java
@Getter @Setter
public class DashboardStatsVO {
    private Long hostTotal;            // HostMapper.selectCount(null)
    private Long practiceSessionTotal; // PracticeSessionMapper.selectCount(null)
    private List<RankVO> rankTop;      // PracticeService.rankList().stream().limit(5)
    private Long learningCardTotal;    // LearningCardMapper.selectCount(null)
    private Long organizationTotal;    // OrganizationMapper.selectCount(null)
}

@Service @RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {
    private final HostMapper hostMapper;
    private final PracticeSessionMapper practiceSessionMapper;
    private final LearningCardMapper learningCardMapper;
    private final OrganizationMapper organizationMapper;
    private final PracticeService practiceService;

    @Override @Transactional(readOnly = true)
    public DashboardStatsVO stats() {
        DashboardStatsVO vo = new DashboardStatsVO();
        vo.setHostTotal(hostMapper.selectCount(null));
        vo.setPracticeSessionTotal(practiceSessionMapper.selectCount(null));
        vo.setLearningCardTotal(learningCardMapper.selectCount(null));
        vo.setOrganizationTotal(organizationMapper.selectCount(null));
        vo.setRankTop(practiceService.rankList().stream().limit(5).toList());
        return vo;
    }
}
```

**OrganizationServiceImpl 关键逻辑**

- `page(...)`：`QueryWrapper` 按 `name/code` 模糊，分页转 `OrganizationDTO`，并 `userMapper.selectCount(eq org_id)` 填充 `userCount`（可用一次 `GROUP BY org_id` 批量查，避免 N+1；简单实现可逐条 count）。
- `create(...)`：校验 `code` 唯一（`selectOne(eq code)` 冲突抛 `BusinessException(VALIDATION_ERROR,"组织编码已存在")`）；`insert` 时置 `createdAt/updatedAt`。
- `delete(id)`：**删除保护**——若 `userMapper.selectCount(new QueryWrapper<User>().eq("org_id", id)) > 0`，抛 `BusinessException(NOT_FOUND, "组织下仍有 N 名用户，无法删除")`；否则 `organizationMapper.deleteById(id)`。
- `list()`：返回全量组织（用户表单下拉）。

**UiForwardController**（SPA 回退，详见 §5.3）

```java
@Controller
public class UiForwardController {
    // 排除 /api /ws /error 与带后缀（静态资源）的路径；覆盖 1~3 段 SPA 路由
    @GetMapping({
        "/{p:^(?!api|ws|error)[^.]*$}",
        "/{p:^(?!api|ws|error)[^.]*/{q:[^.]*$}",
        "/{p:^(?!api|ws|error)[^.]*/{q:[^.]*/{r:[^.]*$}"
    })
    public String forward() {
        return "forward:/index.html";
    }
}
```

---

## 4. 程序调用流程（时序图）

### 4.1 组织 CRUD（创建 + Sa-Token 权限校验）

```mermaid
sequenceDiagram
    participant FE as 前端 organization/index.vue
    participant CT as OrganizationController
    participant SA as Sa-Token 拦截器
    participant SVC as OrganizationServiceImpl
    participant OM as OrganizationMapper
    participant UM as UserMapper
    FE->>CT: POST /api/organizations (OrganizationCreateRequest)
    CT->>SA: 拦截 /api/** → checkLogin + @SaCheckPermission("organization:add")
    SA-->>CT: 通过
    CT->>SVC: create(request)
    SVC->>OM: selectOne(eq code)
    alt 编码已存在
        SVC-->>CT: throw BusinessException(VALIDATION_ERROR)
        CT-->>FE: R.fail(40000,"组织编码已存在")
    else 通过
        SVC->>OM: insert(Organization)
        OM-->>SVC: 自增 id
        SVC-->>CT: OrganizationDTO
        CT-->>FE: R.ok(OrganizationDTO)
    end
```

### 4.2 首页统计加载（前端 → DashboardController → 各 Mapper/Service count → VO）

```mermaid
sequenceDiagram
    participant FE as 前端 analytics/index.vue
    participant API as api/dashboard.ts
    participant CT as DashboardController
    participant SA as Sa-Token 拦截器
    participant SVC as DashboardServiceImpl
    participant HM as HostMapper
    participant PSM as PracticeSessionMapper
    participant LCM as LearningCardMapper
    participant OM as OrganizationMapper
    participant PS as PracticeService
    FE->>API: getDashboardStats()
    API->>CT: GET /api/dashboard/stats
    CT->>SA: 拦截 /api/** → checkLogin（仅登录，无额外权限码）
    SA-->>CT: 通过
    CT->>SVC: stats()
    par 并行聚合
        SVC->>HM: selectCount(null)
        HM-->>SVC: hostTotal
        SVC->>PSM: selectCount(null)
        PSM-->>SVC: practiceSessionTotal
        SVC->>LCM: selectCount(null)
        LCM-->>SVC: learningCardTotal
        SVC->>OM: selectCount(null)
        OM-->>SVC: organizationTotal
        SVC->>PS: rankList()
        PS-->>SVC: List~RankVO~（全量，带 username/rank）
    end
    SVC->>SVC: rankTop = rankList().stream().limit(5)
    SVC-->>CT: DashboardStatsVO
    CT-->>FE: R.ok(DashboardStatsVO)
    FE->>FE: 渲染统计概览卡 + 排名 Top5 表
```

### 4.3 Docker 启动顺序（mysql initdb 建表 → app 启动 DataInitializer 注入种子 → 访问静态前端）

```mermaid
sequenceDiagram
    participant DC as docker compose
    participant MY as mysql 容器
    participant APP as shellforge-app 容器
    participant JAR as Spring Boot 应用
    participant DI as DataInitializer
    participant DB as MySQL(shellforge)
    DC->>MY: 启动 mysql（挂载 SQL/1create_table.sql → /docker-entrypoint-initdb.d）
    MY->>DB: 初始化 shellforge 库 + 建 11 表（含 organization, user.org_id）
    MY->>MY: healthcheck: mysqladmin ping
    DC->>APP: depends_on mysql healthy → 启动 app（构建自 Dockerfile）
    APP->>JAR: java -jar app.jar
    JAR->>DB: 连接 jdbc:mysql://mysql:3306/shellforge
    JAR->>DI: ApplicationRunner.run()
    alt shellforge.data-init.enabled=true 且 user 表为空
        DI->>DB: 插入 super-admin 角色 + 权限码（含 organization:*、menu:system:organization）+ 菜单 + admin/admin123
    else user 表非空
        DI-->>JAR: 跳过
    end
    JAR->>JAR: 托管 src/main/resources/static（前端 dist）+ UiForwardController 回退
    Note over FE,APP: 浏览器访问 http://localhost:8080 → /index.html → SPA 路由
```

---

## 5. Docker 与配置细节

### 5.1 `Dockerfile`（项目根，多阶段）

```dockerfile
# 统一切换 Java 大版本（26 不可用时改 25，构建/运行必须同版本）
ARG JAVA_VERSION=26

# ---- 阶段 1：构建前端 ----
FROM node:22 AS frontend-builder
ENV PNPM_HOME="/pnpm" PATH="$PNPM_HOME:$PATH" \
    NODE_OPTIONS=--max-old-space-size=8192 CI=true TZ=Asia/Shanghai
RUN npm i -g corepack && corepack enable
WORKDIR /frontend
# 复制 pnpm 工作区与锁文件（pnpm-lock.yaml 必须存在；缺失则构建阶段改用 pnpm install）
COPY frontend/pnpm-workspace.yaml frontend/package.json pnpm-lock.yaml* ./
COPY frontend/ ./
RUN --mount=type=cache,id=pnpm-store,target=/pnpm/store \
    (test -f pnpm-lock.yaml && pnpm install --frozen-lockfile || pnpm install)
RUN pnpm run build --filter=@vben/web-antd

# ---- 阶段 2：构建后端 jar（将 dist 打进 static，必须在 package 之前） ----
FROM eclipse-temurin:${JAVA_VERSION}-jdk AS backend-builder
WORKDIR /app
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY src/ src/
COPY --from=frontend-builder /frontend/apps/web-antd/dist ./src/main/resources/static
RUN ./mvnw -B clean package -DskipTests

# ---- 阶段 3：运行 ----
FROM eclipse-temurin:${JAVA_VERSION}-jre AS runtime
WORKDIR /app
COPY --from=backend-builder /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### 5.2 `compose.yaml`（重写）

```yaml
services:
  mysql:
    image: mysql:8
    container_name: shellforge-mysql
    environment:
      MYSQL_DATABASE: shellforge
      MYSQL_ROOT_PASSWORD: ${SHELLFORGE_DB_PASSWORD:-shellforge123}
      TZ: Asia/Shanghai
    ports:
      - "3306:3306"
    volumes:
      - mysql-data:/var/lib/mysql
      # 方案 A：仅挂建表脚本；种子由 DataInitializer 注入（不挂 2insert.sql）
      - ./SQL/1create_table.sql:/docker-entrypoint-initdb.d/1create_table.sql:ro
    healthcheck:
      test: ["CMD", "mysqladmin", "ping", "-h", "localhost", "-p${SHELLFORGE_DB_PASSWORD:-shellforge123}"]
      interval: 10s
      timeout: 5s
      retries: 10
    networks: [shellforge-net]

  app:
    build:
      context: .
      dockerfile: Dockerfile
    container_name: shellforge-app
    depends_on:
      mysql:
        condition: service_healthy
    environment:
      SHELLFORGE_DB_HOST: mysql
      SHELLFORGE_DB_PORT: 3306
      SHELLFORGE_DB_NAME: shellforge
      SHELLFORGE_DB_USER: root
      SHELLFORGE_DB_PASSWORD: ${SHELLFORGE_DB_PASSWORD:-shellforge123}
      SHELLFORGE_SA_JWT_SECRET: ${SHELLFORGE_SA_JWT_SECRET:-pleaseReplaceWithAStrongSecretAtLeast32Chars!!}
      SHELLFORGE_SECURITY_AES_KEY: ${SHELLFORGE_SECURITY_AES_KEY:-GITPadhjsotJDYZHA21h2Bz11Y9DMcJYNybwkGJAJhI=}
      SHELLFORGE_DATA_INIT_ENABLED: "true"
    ports:
      - "8080:8080"
    networks: [shellforge-net]

volumes:
  mysql-data:
networks:
  shellforge-net:
```

### 5.3 SPA 回退实现要点（UiForwardController）

- 用 `@Controller`（非 `@RestController`），返回视图名 `forward:/index.html`，由 Spring 资源处理器最终以 `index.html` 响应，URL 保持不变。
- 映射模式排除：`/api`（API）、`/ws`（WebSocket）、`/error`（错误页）、以及含 `.` 的路径（静态资源 `.js/.css/.png` 等由 `ResourceHandler` 处理，避免被回退劫持）。
- 覆盖 1~3 段 SPA 路由（`/hosts`、`/system/user`、`/cards/knowledge-points`、`/dashboard/analytics` 等），全部当前路由 ≤3 段，足够。
- Sa-Token 拦截器已对 `/api/**` 做 `checkLogin`，回退控制器不拦截 API；刷新 `/system/user` 等子路由时未命中 handler → 404 → 回退到 `index.html` → 前端按 history 路由渲染。

### 5.4 前端构建与路由模式

- 构建命令 `pnpm build:antd`（`--filter=@vben/web-antd`），产物 `frontend/apps/web-antd/dist`，由 Dockerfile 拷贝至 `src/main/resources/static`。
- 默认路由历史为 `createWebHistory`（非 hash），故 SPA 回退必需；若改为 hash 模式则无 404 问题但 URL 带 `#`。本设计保持 history 模式 + 后端回退。

---

## 6. 任务列表（有序、含依赖、按实现顺序）

> 按团队负责人建议分组 A–I，压缩为 T1–T9。优先级：P0 必须。依赖关系见下表与 §6.10 依赖图。
> 后端沿用 MyBatis-Plus / Sa-Token，**无需新增 Maven 依赖**；前端**无需新增 npm 依赖**。

### T1 — SQL 迁移与种子（A）

- **依赖**：无
- **优先级**：P0
- **源文件**：`SQL/1create_table.sql`(N)、`SQL/2insert.sql`(N)、`src/main/resources/schema.sql`(D)、`src/main/resources/application.yml`(M)、`SQL/CREATE.sql`(D 可选)
- **内容**：`schema.sql` 迁为 `SQL/1create_table.sql`，全表/全字段补 `COMMENT`，新增 `organization` 建表 + `user` 加 `org_id`（允许 NULL，软关联）；`SQL/2insert.sql` 写幂等 `INSERT IGNORE` 种子（角色/权限码含 `organization:*`/菜单 `menu:system:organization`/管理员 admin，密码哈希由工程师用 `BCrypt.encode("admin123")` 生成后填入占位）；`application.yml` 加 `shellforge.data-init.enabled: true`；删除根 `schema.sql` 与空 `SQL/CREATE.sql`。

### T2 — 后端实体与表字段（B）

- **依赖**：T1
- **优先级**：P0
- **源文件**：`entity/User.java`(M)、`entity/Organization.java`(N)
- **内容**：`User` 加 `orgId`（`@TableField("org_id")`）；新增 `Organization` 实体（字段同 §3.1，含 `createdAt/updatedAt`，`@TableName("organization")`）。

### T3 — 后端组织 CRUD（C）

- **依赖**：T2
- **优先级**：P0
- **源文件**：`mapper/OrganizationMapper.java`(N)、`service/OrganizationService.java`(N)、`service/impl/OrganizationServiceImpl.java`(N)、`web/controller/OrganizationController.java`(N)、`web/dto/OrganizationDTO.java`(N)、`web/dto/OrganizationCreateRequest.java`(N)、`web/dto/OrganizationUpdateRequest.java`(N)、`web/dto/UserDTO.java`(M)、`web/dto/UserCreateRequest.java`(M)、`web/dto/UserUpdateRequest.java`(M)、`service/UserService.java`(M)、`service/impl/UserServiceImpl.java`(M)
- **内容**：组织 Mapper/Service/Controller/DTO（签名见 §3.3）；`User` 系列 DTO/请求加 `orgId`；`UserServiceImpl.create/update` 透传 `orgId`、`toDTO` 回显 `orgId`。删除保护见 §3.3。

### T4 — 后端 Dashboard 统计接口（D）

- **依赖**：T2、T3（复用 `OrganizationMapper` 与 `PracticeService`）
- **优先级**：P0
- **源文件**：`service/DashboardService.java`(N)、`service/impl/DashboardServiceImpl.java`(N)、`web/controller/DashboardController.java`(N)、`web/dto/DashboardStatsVO.java`(N)
- **内容**：实现 §3.3 的聚合统计；接口仅登录（不加 `@SaCheckPermission`）。

### T5 — 后端 UiForwardController + 静态资源确认（E）

- **依赖**：无（与 T2–T4 并行）
- **优先级**：P0
- **源文件**：`web/controller/UiForwardController.java`(N)
- **内容**：新增 SPA 回退控制器（§3.3 / §5.3）。**已核对 `src/main/resources/static` 当前为空，无 PRD 所述"误放 vue-vben-admin 副本"**，无需清理；确保 `.dockerignore` 不会把过期副本打进 jar（T9 落实）。

### T6 — DataInitializer 扩展（F）

- **依赖**：T1（权限码与 `2insert.sql` 对齐）、T3（控制器权限码一致）
- **优先级**：P0
- **源文件**：`startup/DataInitializer.java`(M)
- **内容**：按钮码新增 `organization:list/add/update/delete`；菜单 `menu:system:organization`（`/system/organization`，父 `menu:system`，icon `lucide:building`，sort 34）；`@Value("${shellforge.data-init.enabled:true}")` 开关，关闭则 `run()` 直接 return；保留既有"user 表空才种子"幂等逻辑。

### T7 — 前端 API / 组织页 / 路由菜单（G）

- **依赖**：T3（组织 API）、T4（看板 API）
- **优先级**：P0
- **源文件**：`api/system/organization.ts`(N)、`api/dashboard.ts`(N)、`views/system/organization/index.vue`(N)、`router/routes/modules/system.ts`(M)、`views/system/user/index.vue`(M，P1 组织下拉)
- **内容**：`organization.ts` 仿 `user.ts`（`pageOrganizations/listOrganizations/createOrganization/updateOrganization/deleteOrganization`）；`dashboard.ts` 定义 `DashboardStatsVO`（`rankTop` 复用 `rank.ts` 的 `RankVO`）与 `getDashboardStats()`；组织页仿用户页（搜索+新增/编辑 a-modal+删除确认+用户数列）；`system.ts` 加 `organization` 子路由（`authority:['super-admin']`, `icon:'lucide:building'`, `title:'组织管理'`）；用户页新增/编辑弹窗加"所属组织"下拉（数据来自 `listOrganizations`）。

### T8 — 前端首页改造去广告（H）

- **依赖**：T4、T7
- **优先级**：P0
- **源文件**：`views/dashboard/analytics/index.vue`(M 重写)、`views/dashboard/workspace/index.vue`(M 清理)、`preferences.ts`(M)、`views/dashboard/analytics/analytics-*.vue`(D 可选)
- **内容**：`analytics` 重写为真实数据看板——`AnalysisOverview` 四卡（主机总数/练习会话总数/学习卡片数/组织数）取 `getDashboardStats()`，下方 `a-table` 展示排名 Top5（用户名/总分/练习次数）；删除伪造概览与演示图表组件。`workspace` 删除 `projectItems`（GitHub/Vue/React/Angular/Html5 外链）、`trendItems`（开源动态）、`quickNavItems` 中 `demos/*` 项（保留内部导航与 `WorkbenchHeader`/待办）。`preferences.ts` 将 `defaultHomePath` 改为 `/dashboard/analytics`（见 §1.3，待确认）。

### T9 — Docker 多阶段构建 + compose + .dockerignore（I）

- **依赖**：T1、T3、T4、T7、T8（需完整前端 dist + 后端 jar）
- **优先级**：P0
- **源文件**：`Dockerfile`(N)、`compose.yaml`(M)、`.dockerignore`(N)、`README.md`/`docs/deploy.md`(N 可选)
- **内容**：按 §5.1 写多阶段 Dockerfile（`ARG JAVA_VERSION`，前端 build→拷 dist 进 static→`./mvnw package`→JRE 运行）；按 §5.2 重写 compose（`mysql` 挂 `1create_table.sql` + `app` `depends_on` healthy）；`.dockerignore` 排除 `node_modules`、`.git`、`target`、`frontend/apps/*/dist`、`.idea`、`docs` 等；补充一键启动说明。

### 6.10 任务依赖图

```mermaid
graph TD
    T1[T1 SQL迁移与种子] --> T2[T2 实体与表字段]
    T2 --> T3[T3 组织CRUD]
    T2 --> T4[T4 Dashboard接口]
    T3 --> T6[T6 DataInitializer扩展]
    T3 --> T7[T7 前端组织页/路由]
    T4 --> T7
    T4 --> T8[T8 首页改造去广告]
    T7 --> T8
    T1 --> T9[T9 Docker/compose]
    T3 --> T9
    T4 --> T9
    T7 --> T9
    T8 --> T9
    T5[T5 UiForwardController] --> T9
```

---

## 7. 依赖包列表

- **后端（Maven）**：**无需新增依赖**。`MyBatis-Plus` 的 `BaseMapper` 已提供 `selectCount/selectPage/insert/updateById`；`Sa-Token`、`spring-security-crypto`(BCrypt)、`lombok` 均已就位。
- **前端（pnpm）**：**无需新增依赖**。`ant-design-vue`、`@vben/common-ui`、`@vben/request`、`vue-router`、`pinia` 均已在 `web-antd` 依赖中。
- **构建期**：Docker 镜像 `node:22`、`eclipse-temurin:${JAVA_VERSION}-jdk/jre`；`mysql:8`。
- **注意**：前端构建依赖 `frontend/pnpm-lock.yaml` 存在（用于 `--frozen-lockfile`）；若缺失，T9 的 Dockerfile 已用 `|| pnpm install` 兜底。

---

## 8. 共享知识（跨文件约定）

- **包名**：后端统一 `io.github.kevin.shellforge`；子包 `entity / mapper / service / service.impl / web.controller / web.dto / config / startup / common / sa`。
- **统一响应体**：`R<T> { code, data, message }`，成功 `code=0`（`ApiCode.SUCCESS`）；失败用 `BusinessException(code, msg)` 由 `GlobalExceptionHandler` 转 `R.fail`。**所有 Controller 返回 `R<?>`**。
- **DTO 命名**：对外 `XxxDTO`；入参 `XxxCreateRequest` / `XxxUpdateRequest`（部分更新，字段可空）；分页用 MyBatis-Plus `IPage<XxxDTO>`，入参 `keyword/current/size`。
- **Sa-Token 权限码命名**：组织按钮 `organization:list/add/update/delete`；菜单资源码 `menu:system:organization`（资源 `/system/organization`，父 `menu:system`）。前端 `v-access="'organization:add'"` 等按码控制按钮；路由 `meta.authority: ['super-admin']` 控制菜单可见。
- **前端 API 文件位置**：组织 `src/api/system/organization.ts`；看板 `src/api/dashboard.ts`；别名 `#/` → `src/`。
- **前端请求约定**：`requestClient` 已配 `baseURL=/api`、成功码 `0`、`responseReturn:'data'`，故 API 方法路径相对 `/api`、返回即业务 `data`（仿 `api/system/user.ts`）。
- **静态资源服务**：Spring Boot 自动托管 `src/main/resources/static`；SPA 子路由回退由 `UiForwardController`（`forward:/index.html`），排除规则见 §5.3。
- **DB 字段约定**：`map-underscore-to-camel-case: true`；时间字段 `LocalDateTime`，由 Service 层在创建/更新时赋值；`user` 为保留字，实体 `@TableName("`user`")`。
- **org_id 软关联**：允许 NULL；删除组织前代码层校验归属用户数；不加强制外键。
- **测试注意（Spring Boot 4.1.0）**：已移除 `@WebMvcTest` / `@MockBean` 切片；新增后端测试请沿用项目既有写法（`@SpringBootTest` + 真实/内存上下文，参考 `SaTokenInterceptorTest`、`HostControllerValidationTest`），勿使用被移除的切片注解。

---

## 9. 待明确事项 / 假设

1. **默认落地页切换（需团队负责人确认）**：代码实际 `defaultHomePath: '/hosts'`，非 analytics/workspace。本设计建议改为 `/dashboard/analytics` 以契合"首页即真实数据看板"的用户故事；若坚持保持 `/hosts` 为落地页，则需求②改造应落在 `/hosts` 或另设入口，且仍须清理 `workspace` 推广信息。请拍板。
2. **Java 26 镜像可用性**：`eclipse-temurin:26-jdk/jre` 若 Docker Hub 未发布，T9 用 `ARG JAVA_VERSION=25` 回退（构建与运行同版本）。构建时需联网拉取 Maven 依赖。
3. **练习会话总数口径**：默认统计全部会话（`selectCount(null)`）；如需仅计已完成评分会话，可加 `eq("status","SCORED")`，请确认口径。
4. **组织删除保护文案**：默认返回 `组织下仍有 N 名用户，无法删除`（`NOT_FOUND` 码）；如需 `VALIDATION_ERROR` 码可调整。
5. **`2insert.sql` 管理员密码哈希**：方案 A 下 Docker 不自动执行该脚本；脚本内 admin 密码哈希为占位，需工程师用 `new BCryptPasswordEncoder().encode("admin123")` 生成后填入，保证离线备份可用。
6. **前端 `pnpm-lock.yaml`**：T9 多阶段构建依赖锁文件存在；若仓库未提交，构建阶段自动降级 `pnpm install`（已在 Dockerfile 兜底）。
7. **`src/main/resources/static` 干净性**：已核实当前为空，无 PRD 所述误放 vue-vben-admin 副本；T5/T9 仅需确保不被旧副本污染（`.dockerignore` 不忽略 static，但仓库内本就无副本）。

---

## 10. 落地点检（给工程师的速查）

- 后端新增类计数：实体 1、Mapper 1、Service 接口+实现 2 组（组织 + 看板）、Controller 3（`Organization`/`Dashboard`/`UiForward`）、DTO 4（`OrganizationDTO`/`Create`/`Update`/`DashboardStatsVO`）。
- 修改类：User 实体+3 个 DTO+UserService/Impl、DataInitializer、application.yml。
- 前端新增：2 个 API + 1 个页面；修改：2 个 dashboard 视图 + system 路由 + user 页面 + preferences。
- Docker：1 Dockerfile + 1 compose.yaml + 1 .dockerignore。
- 一键启动：`docker compose up --build` → `http://localhost:8080`，登录 `admin/admin123`。
