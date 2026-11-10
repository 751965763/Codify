# ShellForge 后端 CRUD 重构 — 架构规划与任务分解

> 产出人：高见远（Bob / 架构师）　|　交付对象：主理人 齐活林　|　状态：规划（不含实现代码）
> 关联蓝图：`markDown文档勿删/教学平台/后端优化方案.md`

---

## 0. 技术基线与总结论

| 项 | 现状 | 本方案处理 |
|---|---|---|
| 框架 | Spring Boot **4.1.0** | 不变 |
| JDK | **Java 26**（`<java.version>26</java.version>`） | **严禁改为 17**，不新增 source/target |
| 持久层 | MyBatis-Plus **3.5.17**（`mybatis-plus-spring-boot4-starter`） | 不变 |
| 包基线 | `io.github.kevin.shellforge` | 所有新类落入此基线 |
| 异常/响应 | `BusinessException` / `ApiCode` / `R` / `GlobalExceptionHandler` 已就绪 | 复用，不另起炉灶 |
| DTO/Request 位置 | 全部在 `io.github.kevin.shellforge.web.dto`（**无独立 request 包**） | 转换器统一引用该包 |
| Mapper | 10 个候选 Mapper 均为 `extends BaseMapper<E> {}`（无自定义方法） | 父类 `@Autowired BaseMapper<E>` 可完全取代子类自持的 typed mapper |

**总结论**：采用蓝图中的 `HasAudit + AuditMetaObjectHandler + AbstractCrudService<E,D,C,U> + MapStruct 转换器` 模板。
- **纳入 10 个标准 CRUD 模块**：User、Role、Organization、KnowledgePoint、Host、HostGroup、QuickCommand、QuickCommandGroup、SysMenu、Permission。
- **排除（本轮不纳入）**：SysOperationLog（无 request 级 create/update/delete，属 write-once + 区间清理）；以及教学域（Chapter/LearningCard/LearningRecord/Practice*）与评分/AI 域（ExamRecord/ExamGrade/AiGrade），留待第二批评估。

---

## (a) 范围结论表

| 模块 | 纳入 | 理由 | 关键差异逻辑落点 |
|---|---|---|---|
| **User** | ✅ | 标准 create/update/delete + 大量自定义方法 | 密码 BCrypt 加密、assignRoles 清 user_role、orgName/roleIds 回填、getByUsername/getById(entity)/updateLastLogin/saveOrUpdate 自定义 |
| **Role** | ✅ | 蓝图样本模块 | code 唯一性、删前清 role_permission、assignPermissions 自定义、permissionIds 回填 |
| **Organization** | ✅ | 标准 CRUD + 聚合统计 | code 唯一性、删除前校验归属用户数、page/list 批量聚合 userCount（防 N+1） |
| **KnowledgePoint** | ✅ | **最简样本**（U==C，无独立 UpdateRequest） | 删前清 card_knowledge_point；create 无唯一校验 |
| **Host** | ✅ | 标准 CRUD + 凭据加密 | 凭据 CryptoService 加密、多租户 userId 注入、validateCredentials、loadDecrypted 自定义、list(groupId) 自定义 |
| **HostGroup** | ✅ | 标准 CRUD + 树 | 父节点校验、多租户 userId、tree() 自定义、删前校验子分组/主机 |
| **QuickCommand** | ✅ | 标准 CRUD | 分组存在性校验、page(groupId,keyword) 自定义、删前无级联 |
| **QuickCommandGroup** | ✅ | 标准 CRUD + 树 | name 唯一性、多租户 userId、删前校验命令数、list() 自定义 |
| **SysMenu** | ✅ | 标准 CRUD + 两级树 | 模块/菜单节点分支创建、节点类型一致性校验、tree()/list() 自定义、删由 DB CASCADE |
| **Permission** | ✅ | 标准 CRUD + 关联菜单 | code 唯一性、menuId 指向菜单节点校验、删前清 role_permission、menuName 批量回填、tree()@Deprecated/listByMenuId 自定义 |
| **SysOperationLog** | ❌ | 接口仅 `page/clear/saveAsync/entity)/exportAll`，**无 request 级 create/update/delete/getOne** | 不符合模板，保持原样 |
| ExamRecord / ExamGrade / AiGrade | ❌ | 评分/AI 类，含打分与 AI 调用等复杂业务，非简单映射 | 留待第二批 |
| Chapter / LearningCard / LearningRecord / Practice* | ❌（本轮） | 教学域，含 card_knowledge_point 关联与树形结构，自定义逻辑多 | 建议第二批独立评估后再定 |

---

## (b) 完整文件清单表

> 路径基：`f:/BaiduSyncdisk/workplace/IdeaProjects/ShellForge/src/main/java/io/github/kevin/shellforge`

### 新建文件（14 个）

| # | 绝对路径 | 职责 |
|---|---|---|
| 1 | `common/HasAudit.java` | 审计字段标记接口（`set/getCreatedAt/UpdatedAt`） |
| 2 | `config/AuditMetaObjectHandler.java` | MP `MetaObjectHandler`，`insertFill`/`updateFill` 自动填 createdAt/updatedAt |
| 3 | `service/base/AbstractCrudService.java` | 通用 CRUD 模板基类（create/update/delete/getOne + 钩子 + findById + fillAudit 兜底 + `@Autowired BaseMapper<E>`） |
| 4 | `converter/UserConvertMapper.java` | User ↔ UserDTO / UserCreateRequest / UserUpdateRequest |
| 5 | `converter/RoleConvertMapper.java` | Role ↔ RoleDTO / RoleCreateRequest / RoleUpdateRequest（ignore permissionIds） |
| 6 | `converter/OrganizationConvertMapper.java` | Organization ↔ DTO / Create / Update |
| 7 | `converter/KnowledgePointConvertMapper.java` | KnowledgePoint ↔ DTO / Create（U==C，applyUpdate 源为 CreateRequest） |
| 8 | `converter/HostConvertMapper.java` | Host ↔ DTO / Create / Update（忽略明文字段 password/privateKey/passphrase） |
| 9 | `converter/HostGroupConvertMapper.java` | HostGroup ↔ DTO / Create / Update |
| 10 | `converter/QuickCommandConvertMapper.java` | QuickCommand ↔ DTO / Create / Update |
| 11 | `converter/QuickCommandGroupConvertMapper.java` | QuickCommandGroup ↔ DTO / Create / Update |
| 12 | `converter/SysMenuConvertMapper.java` | SysMenu ↔ DTO / Create / Update |
| 13 | `converter/PermissionConvertMapper.java` | Permission ↔ DTO / Create / Update（ignore menuName） |
| 14 | `pom.xml`（修改，列在此仅为对照） | 见 (d) |

### 修改文件

| 类别 | 文件（10 个） | 改动要点 |
|---|---|---|
| **pom.xml** | `pom.xml` | 新增 mapstruct 依赖 + 在两个 compiler execution 的 `annotationProcessorPaths` 追加 mapstruct-processor 与 lombok-mapstruct-binding（见 d） |
| **实体（10）** | `entity/User.java`、`entity/Role.java`、`entity/Organization.java`、`entity/KnowledgePoint.java`、`entity/Host.java`、`entity/HostGroup.java`、`entity/QuickCommand.java`、`entity/QuickCommandGroup.java`、`entity/SysMenu.java`、`entity/Permission.java` | ① 类声明加 `implements HasAudit`；② `createdAt` 加 `@TableField(value="created_at", fill=FieldFill.INSERT)`，`updatedAt` 加 `@TableField(value="updated_at", fill=FieldFill.INSERT_UPDATE)`。其余不动（`@Getter @Setter` 已提供审计字段 get/set） |
| **Service 实现（10）** | `service/impl/*ServiceImpl.java`（对应 10 模块） | ① 改 `extends AbstractCrudService<E,D,C,U> implements XxxService`；② 删手写 `findById`/`toDTO` 样板与手动 `setCreatedAt/setUpdatedAt`；③ 实现 4 个抽象方法（委托转换器）+ `resourceName()`；④ 差异逻辑移入 `beforeCreate/beforeUpdate/beforeDelete/afterCreate` 或保留为自定义方法；⑤ 删除冗余的 typed 主实体 Mapper 字段，改用继承的 `baseMapper`；⑥ 保留关联表 Mapper 字段 |
| **Service 接口（10）** | `service/XxxService.java`（对应 10 模块） | 仅按需补充：Organization/Host/HostGroup/QuickCommandGroup 已有 `get(Long)` → impl 中 `get(Long){return getOne(id);}` 委托（接口不改名）；其余模块**可选**加 `getOne(Long)`（Controller 未用，非必须） |

### 明确不改动（避免回归）

| 类别 | 说明 |
|---|---|
| **Controller（10 个）** | 方法签名完全不变（`RoleController` 等仍调 `page/list/create/update/delete/...`） |
| **Mapper（10 个）** | 已 `extends BaseMapper<E>`，无文件改动；仅从 impl 中移除冗余的 typed 字段引用 |
| **DTO / Request（web/dto 下 10 组）** | 多数不动；需工程师逐文件确认具备无参构造 + setter（@Data/@Setter），供 MapStruct 生成实现 |
| **SysOperationLog 全家** | 排除，保持原样 |

---

## (c) 有序任务清单

> 原则：**先地基（T0）后模块（T1–T10）**。T1–T10 彼此独立，可在 T0 编译通过后并行；建议先以 Role（T2）验证整条 MapStruct+MP 编译链路，再铺开其余。

| 编号 | 任务 | 依赖 | 产出文件 | 优先级 |
|---|---|---|---|---|
| **T0** | **地基：pom 依赖 + 三个基类/接口** | 无 | `pom.xml`(改)、`common/HasAudit.java`、`config/AuditMetaObjectHandler.java`、`service/base/AbstractCrudService.java` | P0 |
| T1 | User 模块重构 | T0 | `entity/User.java`(改)、`converter/UserConvertMapper.java`、`service/impl/UserServiceImpl.java`(改)、`service/UserService.java`(改/核对) | P0 |
| T2 | Role 模块重构（先验证编译链路） | T0 | `entity/Role.java`(改)、`converter/RoleConvertMapper.java`、`service/impl/RoleServiceImpl.java`(改)、`service/RoleService.java`(核对) | P0 |
| T3 | Organization 模块重构 | T0 | `entity/Organization.java`(改)、`converter/OrganizationConvertMapper.java`、`service/impl/OrganizationServiceImpl.java`(改)、`service/OrganizationService.java`(核对) | P1 |
| T4 | KnowledgePoint 模块重构（最简） | T0 | `entity/KnowledgePoint.java`(改)、`converter/KnowledgePointConvertMapper.java`、`service/impl/KnowledgePointServiceImpl.java`(改)、`service/KnowledgePointService.java`(核对) | P1 |
| T5 | Host 模块重构 | T0 | `entity/Host.java`(改)、`converter/HostConvertMapper.java`、`service/impl/HostServiceImpl.java`(改)、`service/HostService.java`(核对) | P1 |
| T6 | HostGroup 模块重构 | T0 | `entity/HostGroup.java`(改)、`converter/HostGroupConvertMapper.java`、`service/impl/HostGroupServiceImpl.java`(改)、`service/HostGroupService.java`(核对) | P1 |
| T7 | QuickCommand 模块重构 | T0 | `entity/QuickCommand.java`(改)、`converter/QuickCommandConvertMapper.java`、`service/impl/QuickCommandServiceImpl.java`(改)、`service/QuickCommandService.java`(核对) | P2 |
| T8 | QuickCommandGroup 模块重构 | T0 | `entity/QuickCommandGroup.java`(改)、`converter/QuickCommandGroupConvertMapper.java`、`service/impl/QuickCommandGroupServiceImpl.java`(改)、`service/QuickCommandGroupService.java`(核对) | P2 |
| T9 | SysMenu 模块重构 | T0 | `entity/SysMenu.java`(改)、`converter/SysMenuConvertMapper.java`、`service/impl/SysMenuServiceImpl.java`(改)、`service/SysMenuService.java`(核对) | P2 |
| T10 | Permission 模块重构 | T0 | `entity/Permission.java`(改)、`converter/PermissionConvertMapper.java`、`service/impl/PermissionServiceImpl.java`(改)、`service/PermissionService.java`(核对) | P2 |
| **T11** | **集成验证**：`mvn compile` + 启动 + 逐模块冒烟（create/update/delete/getOne + page/list + 差异逻辑） | T1–T10 | 编译通过 + 冒烟记录 | P0 |

### 每个模块任务（T1–T10）统一子步骤

- **① 实体**：加 `implements HasAudit` + `createdAt`/`updatedAt` 的 `@TableField(fill=...)`（合并已有 `value`）。
- **② 转换器**：新建 `XxxConvertMapper`（`@Mapper(componentModel="spring")`），方法 `toDTO` / `toEntity(C)` / `applyUpdate(U, @MappingTarget E)`，并用 `@BeanMapping(nullValuePropertyMappingStrategy=IGNORE)` + 忽略 id/审计字段/富字段。
- **③ 实现**：`extends AbstractCrudService<E,D,C,U> implements XxxService`；删 `findById`/`toDTO` 样板与手动审计；实现 `toDTO/toCreateEntity/applyUpdate/resourceName`；差异逻辑入钩子或自定义方法；删除 typed 主实体 Mapper 字段改用 `baseMapper`，保留关联表 Mapper 字段。
- **④ 接口**：核对签名不变；对 `get(Long)` 模块在 impl 中委托 `getOne`；其余可选加 `getOne`。

---

## (d) pom 精确 diff

### d.1 新增依赖（放入 `<dependencies>`，紧接 lombok 依赖之后）

```xml
<!-- MapStruct：编译期生成 DTO/实体映射实现 -->
<dependency>
    <groupId>org.mapstruct</groupId>
    <artifactId>mapstruct</artifactId>
    <version>1.5.5.Final</version>
</dependency>
```

### d.2 修改 `maven-compiler-plugin` 的 `annotationProcessorPaths`

当前 `pom.xml` 的 `maven-compiler-plugin` 含 **两个** `execution`（`default-compile` 与 `default-testCompile`），各自有独立的 `<annotationProcessorPaths>`（目前仅 lombok）。**两者都需替换**为下面的内容（顺序：Lombok → MapStruct → binding）：

```xml
<annotationProcessorPaths>
    <!-- ⚠️ 顺序重要：Lombok 必须在 MapStruct 之前，binding 放最后 -->
    <path>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok</artifactId>
    </path>
    <path>
        <groupId>org.mapstruct</groupId>
        <artifactId>mapstruct-processor</artifactId>
        <version>1.5.5.Final</version>
    </path>
    <path>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok-mapstruct-binding</artifactId>
        <version>0.2.0</version>
    </path>
</annotationProcessorPaths>
```

> **禁止事项**：不得改动 `<java.version>26</java.version>`；不得新增 `<source>17</source>`/`<target>17</target>`（蓝图示例里的 17 是错的，本项目用 Java 26，由 spring-boot parent 管理）。

---

## (e) 风险与矛盾清单

| # | 风险/矛盾 | 处理方案 |
|---|---|---|
| 1 | **JDK 26 vs MapStruct 1.5.5**：MapStruct 1.5.5 官方支持上限为 JDK 21，JDK 26 上跑注解处理器存在兼容性风险 | T0 后先用 Role 单模块验证编译；若报错升级 MapStruct 至 1.6.x 或调整编译器参数 |
| 2 | **Lombok + MapStruct 协作**：缺 `lombok-mapstruct-binding` 会导致 MapStruct 看不到 Lombok 生成的 get/set，编译失败 | 已在 (d.2) 加入 binding 0.2.0，顺序正确 |
| 3 | **两处 annotationProcessorPaths**：`default-compile` 与 `default-testCompile` 各有一份，易漏改其一 | (d.2) 要求两处都替换；自测 `mvn compile` 与 `mvn test-compile` |
| 4 | **JDK 版本**：蓝图示例写 `source/target=17` | 本项目保持 26，严禁改动（已在上文强调） |
| 5 | **实体用 `@Getter @Setter` 非 `@Data`** | 实现 `HasAudit` 仅需 `implements HasAudit`，审计字段 get/set 已由 `@Getter/@Setter` 提供，无需新增方法 |
| 6 | **基类 `getOne(Long)` 与接口命名冲突**：Organization/Host/HostGroup/QuickCommandGroup 接口用 `get(Long)`；Role/KnowledgePoint/QuickCommand/Permission/SysMenu 无单查 | 基类保留 `getOne`；有 `get(Long)` 的 4 个模块在 impl 重写 `get(Long id){ return getOne(id); }` 委托；其余接口**不改名、可选**加 `getOne`。Controller 不受影响 |
| 7 | **冗余 typed Mapper 字段**：蓝图子类既用父类 `baseMapper` 又自持 `RoleMapper roleMapper` | 本项目所有 Mapper 仅 `extends BaseMapper<E>` 无自定义方法 → **删除子类中的 typed 主实体 Mapper 字段，统一用继承的 `baseMapper`**；仅保留关联表 Mapper（RolePermissionMapper/UserRoleMapper/CardKnowledgePointMapper）为显式字段 |
| 8 | **差异逻辑必须保留**（否则丢业务） | 唯一性校验(code/name/username)→`beforeCreate/beforeUpdate`；关联表清理(role_permission/user_role/card_knowledge_point)→`beforeDelete`；密码/凭据加密(User/Host)→覆写 `toCreateEntity/applyUpdate`；多租户 userId 注入(Host/HostGroup/QuickCommandGroup)→`toCreateEntity` 或 `beforeCreate`；树构建(HostGroup.tree/SysMenu.tree)→自定义方法；批量回填(userCount/menuName/roleIds)→覆写 `toDTO` + page/list 批量 |
| 9 | **富字段 toDTO 需额外查询**（Role.permissionIds、User.roleIds+orgName、Organization.userCount、Permission.menuName） | 子类覆写 `toDTO(E)` 做单条回填（基类 getOne/create/update 走此路径，量小可接受）；page/list 改批量回填防 N+1 |
| 10 | **DTO/Request 须 MapStruct 友好**（无参构造 + setter） | 工程师在 T1–T10 逐文件确认 `web/dto` 下 10 组 DTO/Request 均有 setter（@Data/@Setter）；UserDTO/OrganizationDTO/PermissionDTO/SysMenuDTO 的富字段在 converter 用 `ignore` + 子类回填 |
| 11 | **KnowledgePoint 的 U==C** | `update(Long, KnowledgePointCreateRequest)`，`AbstractCrudService<KnowledgePoint, KnowledgePointDTO, KnowledgePointCreateRequest, KnowledgePointCreateRequest>`；转换器 `applyUpdate` 源类型为 CreateRequest |
| 12 | **SysMenu/Permission 的 create 含分支/校验** | 模块/菜单分支、menuId 校验、默认 type 无法纯 MapStruct → 在 `toCreateEntity` 覆写中处理分支/默认值，`beforeCreate` 做校验 |
| 13 | **MetaObjectHandler 与 `fillAuditOn*` 重复设置** | `strictInsertFill` 仅填空值、`fillAuditOnCreate` 仅当 null 时设置，互不冲突；保留兜底下层更稳 |
| 14 | **既有 N+1**（如 RoleServiceImpl.toDTO 每角色一次查 permission） | 重构后仍逐条 toDTO 会保留 N+1；建议 page/list 改用批量回填（蓝图已示 Role 示例）。列为**改进项，非阻断** |
| 15 | **事务一致性** | 基类 create/update/delete/getOne 已 `@Transactional`；自定义 page/list 保持 `@Transactional(readOnly=true)`；assignPermissions 等自定义写操作保持 `@Transactional` |

---

## (f) 待主理人/用户确认的问题

- **Q1**：SysOperationLog 本轮**排除**（无标准 create/update/delete），是否认可？
- **Q2**：User 的 `getById(Long)` 返回**实体 User**（供鉴权/其他 Service 使用），是否保留为独立方法、不并入 `getOne`？
- **Q3**：接口单查方法——仅在已有 `get(Long)` 的 4 个模块做委托（最小改动），还是**统一**给全部候选接口新增 `getOne(Long)`？我建议前者。
- **Q4**：教学域（Chapter/LearningCard/LearningRecord/Practice*）与评分/AI 域（ExamRecord/ExamGrade/AiGrade）本轮**均不纳入**，留第二批，是否认可？
- **Q5**：建议 T0 后**先以 Role 单模块**跑通 MapStruct+MP 编译链路（验证 JDK 26 兼容性），再并行铺开其余 9 个模块。是否同意此推进顺序？
- **Q6**：`web/dto` 下 10 组 DTO/Request 是否均具备无参构造 + setter（MapStruct 必需）？若无，需在对应任务中补 `@Data`/`@Setter`。

---

## 附录 A：类结构图（mermaid）

```mermaid
classDiagram
    class HasAudit {
        <<interface>>
        +setCreatedAt(LocalDateTime)
        +setUpdatedAt(LocalDateTime)
        +getCreatedAt() LocalDateTime
        +getUpdatedAt() LocalDateTime
    }

    class AbstractCrudService~E, D, C, U~ {
        <<abstract>>
        #BaseMapper~E~ baseMapper
        +create(C) D
        +update(Long, U) D
        +delete(Long) void
        +getOne(Long) D
        #findById(Long) E
        #fillAuditOnCreate(E) void
        #fillAuditOnUpdate(E) void
        #toDTO(E) D*
        #toCreateEntity(C) E*
        #applyUpdate(U, E) void*
        #resourceName() String*
        #beforeCreate(C) void
        #beforeUpdate(U, E) void
        #beforeDelete(E) void
        #afterCreate(E) void
        #afterDelete(E) void
    }

    class RoleServiceImpl {
        -RolePermissionMapper rolePermissionMapper
        -RoleConvertMapper convertMapper
        +resourceName() String
        +get(Long) RoleDTO
        +page(...) IPage~RoleDTO~
        +assignPermissions(Long, List) void
    }

    class RoleService {
        <<interface>>
        +create(RoleCreateRequest) RoleDTO
        +update(Long, RoleUpdateRequest) RoleDTO
        +delete(Long) void
        +page(...) IPage~RoleDTO~
        +assignPermissions(Long, List) void
    }

    class RoleConvertMapper {
        <<interface>>
        +toDTO(Role) RoleDTO
        +toEntity(RoleCreateRequest) Role
        +applyUpdate(RoleUpdateRequest, @MappingTarget Role) void
    }

    class Role {
        +Long id
        +String name
        +String code
        +LocalDateTime createdAt
        +LocalDateTime updatedAt
    }

    class RoleDTO {
        +Long id
        +String name
        +String code
        +List~Long~ permissionIds
    }

    HasAudit <|.. Role : implements
    AbstractCrudService <|-- RoleServiceImpl
    RoleService <|.. RoleServiceImpl
    RoleServiceImpl ..> RoleConvertMapper : uses
    RoleServiceImpl ..> Role : baseMapper
    RoleConvertMapper ..> Role
    RoleConvertMapper ..> RoleDTO
    RoleServiceImpl ..> RoleDTO

    note for AbstractCrudService "其余 9 个模块（User/Organization/\nKnowledgePoint/Host/HostGroup/\nQuickCommand/QuickCommandGroup/\nSysMenu/Permission）同构：\n各自 XxxServiceImpl 继承本基类，\n各自 XxxConvertMapper 映射"
```

## 附录 B：create 调用时序图（mermaid）

```mermaid
sequenceDiagram
    participant C as XxxController
    participant S as XxxServiceImpl (extends AbstractCrudService)
    participant H as beforeCreate (钩子)
    participant M as XxxConvertMapper
    participant AH as AuditMetaObjectHandler
    participant BM as BaseMapper~E~ (baseMapper)
    participant D as XxxDTO

    C->>S: create(C request)
    S->>H: beforeCreate(request)  %% 唯一性/存在性校验
    S->>M: toCreateEntity(request)  %% 覆写可在此加密/注入 userId
    S->>S: fillAuditOnCreate(entity)  %% 兜底：仅 null 时设
    S->>BM: insert(entity)
    BM->>AH: insertFill(metaObject)  %% 自动填 createdAt/updatedAt
    AH-->>BM: 填值
    S->>S: afterCreate(entity)  %% 可选：写事件/日志
    S->>M: toDTO(entity)
    M-->>D: XxxDTO
    S-->>C: R.ok(DTO)
```

> 说明：若 DTO 含富字段（permissionIds/roleIds/orgName/userCount/menuName），`toDTO` 在子类中覆写为「转换器基础映射 + 单条 DB 回填」；page/list 走批量回填以避免 N+1。
