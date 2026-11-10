# ShellForge 学习卡片「章节 + 时长 + 进度解锁」系统设计与任务分解

> 架构师：高见远（Bob）｜版本：v1.0｜基于 PRD（许清楚）与代码现状探查
> 说明：本设计已采纳 PRD 的 4 项推荐方案（时长语义 / 扁平有序章节 / 前章全完成解锁 / 进度展示）；第 6 节 8 项待明确均已与产品（许清楚）确认，结论见该节，【T 系列任务可按确认结论落地】。

---

## Part A：系统设计方案

### 1. 实现方案与框架选型

**技术挑战**
1. 卡片归属章节、按章节顺序解锁（解锁为"派生状态"，不落库，读取时计算）。
2. 学习时长累计达标才标记"已学完"，需前端计时 + 后端累计校验。
3. 进度聚合（全局 + 章节维度）需跨 `learning_card` / `learning_record` / `chapter` 三表统计。

**框架选型（沿用现有栈，零新增依赖）**
- 后端：Spring Boot 4.x + MyBatis-Plus + MySQL 8 + Sa-Token（权限）。新增 `chapter`、`learning_record` 表与 `learning_card` 扩展列，沿用 `Entity/Mapper/Service/Controller/DTO` 分层。
- 前端：Vite 8 + vue-vben-admin（web-naive）+ naive-ui（全局注册，命名空间导入）。新增章节页、卡片页扩展、学习弹窗组件。
- 架构模式：标准分层 + 前端"页面 / API 分离"。解锁与进度计算放在 `ProgressService`（只读聚合），学习计时核心在 `LearningRecordService`。

**关键设计决策**
- 章节为**扁平有序**（`chapter` 单表 + `sort` 升序），非树形；参考 `HostGroup` 的 CRUD 形态但**不设 `user_id`（全局）**，与 `learning_card` 全局可见保持一致（详见待明确事项 #2）。
- 解锁状态**不持久化**：按 `sort` 顺序，第 1 章恒解锁；第 N 章解锁 ⟺ 第 N-1 章内全部 `status=1` 卡片均存在 `DONE` 学习记录。
- 学习记录以 `(user_id, card_id)` 唯一，重复学习**累计叠加、达标即 DONE、不回退**。

### 2. 数据库设计（MySQL 8）

> 完整可执行的迁移脚本同时落地于 `SQL/10_chapter_learning.sql`（与下方一致）。所有变更幂等，支持重复执行。

**(1) `learning_card` 扩展（ALTER，列存在则跳过）**
```sql
ALTER TABLE learning_card ADD COLUMN chapter_id            BIGINT NULL COMMENT '所属章节ID' AFTER status;
ALTER TABLE learning_card ADD COLUMN required_duration_sec INT   NULL COMMENT '要求学习时长(秒), >=15' AFTER chapter_id;
CREATE INDEX IF NOT EXISTS idx_lc_chapter ON learning_card (chapter_id);
```

**(2) `chapter` 表（新建，扁平有序，全局共享）**
```sql
-- 注意：chapter 为全局共享课程体系（产品确认无 user_id）；字段按产品最终清单
--       (id,name,description,sort,status,createdAt,updatedAt)，不含 created_by。
CREATE TABLE IF NOT EXISTS chapter (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '章节ID',
  name         VARCHAR(128) NOT NULL COMMENT '章节名称',
  description  VARCHAR(512) DEFAULT NULL COMMENT '描述',
  sort         INT NOT NULL DEFAULT 0 COMMENT '排序(升序, 越小越靠前)',
  status       TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态:1启用 0禁用',
  created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_chapter_name (name),
  KEY idx_chapter_sort (sort)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习章节(扁平有序, 全局共享)';
```

**(3) `learning_record` 表（新建，按用户-卡片）**
```sql
CREATE TABLE IF NOT EXISTS learning_record (
  id                      BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '学习记录ID',
  user_id                BIGINT NOT NULL COMMENT '用户ID',
  card_id                BIGINT NOT NULL COMMENT '卡片ID',
  chapter_id             BIGINT DEFAULT NULL COMMENT '章节ID(冗余, 便于统计)',
  status                 VARCHAR(16) NOT NULL DEFAULT 'LEARNING' COMMENT '状态:LEARNING/DONE',
  accumulated_duration_sec INT NOT NULL DEFAULT 0 COMMENT '累计学习时长(秒)',
  required_duration_sec  INT NOT NULL DEFAULT 15 COMMENT '要求时长(秒)',
  started_at             DATETIME DEFAULT NULL COMMENT '首次开始时间',
  completed_at           DATETIME DEFAULT NULL COMMENT '完成时间',
  created_at             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_lr_user_card (user_id, card_id),
  KEY idx_lr_user (user_id),
  KEY idx_lr_chapter (chapter_id),
  KEY idx_lr_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习记录(按用户-卡片)';
```

**(4) 权限码种子（幂等，挂到 `/cards` 菜单）**
```sql
INSERT IGNORE INTO permission (code, name, type, menu_id, sort, status, created_at, updated_at)
SELECT v.code, v.name, 'BUTTON', sm.id, v.sort, 1, NOW(), NOW()
FROM (SELECT 'chapter:list' code,'章节列表' name,10 sort UNION ALL
      SELECT 'chapter:add','章节新增',11 UNION ALL
      SELECT 'chapter:update','章节编辑',12 UNION ALL
      SELECT 'chapter:delete','章节删除',13 UNION ALL
      SELECT 'learning:study','学习打卡',14 UNION ALL
      SELECT 'learning:progress','学习进度',15) v
JOIN sys_menu sm ON sm.menu_path = '/cards'
WHERE NOT EXISTS (SELECT 1 FROM permission p2 WHERE p2.code = v.code);

INSERT IGNORE INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r, permission p
WHERE r.code = 'super-admin'
  AND p.code IN ('chapter:list','chapter:add','chapter:update','chapter:delete');

INSERT IGNORE INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r, permission p
WHERE p.code IN ('learning:study','learning:progress');
```

> ⚠️ `startup/DataInitializer.ensureTablesExist()` 硬编码了 `learning_card` 的建表语句（当前**不含** `chapter_id` / `required_duration_sec`），并逐个 `CREATE TABLE IF NOT EXISTS`。为保证"全新库由 DataInitializer 建表"也与迁移一致，T4 需同步更新该类：在 `learning_card` DDL 中补两列，并补 `chapter` / `learning_record` 两张表的 `CREATE TABLE IF NOT EXISTS`。

### 3. 文件列表（相对路径）

**后端（包名 `io.github.kevin.shellforge`）**
| 文件 | 操作 |
|---|---|
| `src/main/java/io/github/kevin/shellforge/entity/Chapter.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/entity/LearningRecord.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/entity/LearningCard.java` | 修改（+chapterId, +requiredDurationSec） |
| `src/main/java/io/github/kevin/shellforge/common/enums/LearningStatus.java` | 新增（LEARNING / DONE） |
| `src/main/java/io/github/kevin/shellforge/mapper/ChapterMapper.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/mapper/LearningRecordMapper.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/mapper/LearningCardMapper.java` | 修改（可选：按 chapterId 查询） |
| `src/main/java/io/github/kevin/shellforge/service/ChapterService.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/service/impl/ChapterServiceImpl.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/service/LearningRecordService.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/service/impl/LearningRecordServiceImpl.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/service/ProgressService.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/service/impl/ProgressServiceImpl.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/web/controller/ChapterController.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/web/controller/LearningRecordController.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/web/controller/ProgressController.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/web/dto/ChapterDTO.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/web/dto/ChapterCreateRequest.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/web/dto/ChapterUpdateRequest.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/web/dto/LearningRecordDTO.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/web/dto/GlobalProgressVO.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/web/dto/ChapterProgressVO.java` | 新增 |
| `src/main/java/io/github/kevin/shellforge/web/dto/LearningCardDTO.java` | 修改（+chapterId/+chapterName/+requiredDurationSec/+learningStatus/+accumulatedDurationSec） |
| `src/main/java/io/github/kevin/shellforge/web/dto/LearningCardCreateRequest.java` | 修改（+chapterId, +requiredDurationSec @Min(15)） |
| `src/main/java/io/github/kevin/shellforge/web/dto/LearningCardUpdateRequest.java` | 修改（+chapterId, +requiredDurationSec @Min(15)） |
| `src/main/java/io/github/kevin/shellforge/service/impl/LearningCardServiceImpl.java` | 修改（create/update/toDTO 处理章节与时长） |
| `src/main/java/io/github/kevin/shellforge/startup/DataInitializer.java` | 修改（ensureTablesExist 补表/列） |

**SQL**
| 文件 | 操作 |
|---|---|
| `SQL/10_chapter_learning.sql` | 新增（建表/改表/权限种子，幂等） |

**前端（`frontend/apps/web-naive/src`）**
| 文件 | 操作 |
|---|---|
| `api/system/chapter.ts` | 新增 |
| `api/system/learning.ts` | 新增（start / heartbeat / complete / progress） |
| `api/system/card.ts` | 修改（类型补 chapterId/requiredDurationSec/learningStatus；可选进度字段） |
| `views/system/chapter/index.vue` | 新增（章节管理页） |
| `views/system/card/index.vue` | 修改（章节筛选、时长字段、进度条、锁定态） |
| `views/system/card/StudyDialog.vue` | 新增（学习弹窗：计时+标记完成） |
| `router/routes/modules/shellforge.ts` | 修改（注册 `/chapters` 路由） |

### 4. 数据结构与接口（Mermaid classDiagram）

```mermaid
classDiagram
    class LearningStatus {
        <<enumeration>>
        LEARNING
        DONE
    }
    class LearningCard {
        +Long id
        +String title
        +String content
        +String difficulty
        +String tags
        +Integer status
        +Long createdBy
        +LocalDateTime createdAt
        +LocalDateTime updatedAt
        +Long chapterId
        +Integer requiredDurationSec
    }
    class Chapter {
        +Long id
        +String name
        +String description
        +Integer sort
        +Integer status
        +LocalDateTime createdAt
        +LocalDateTime updatedAt
    }
    class LearningRecord {
        +Long id
        +Long userId
        +Long cardId
        +Long chapterId
        +LearningStatus status
        +Integer accumulatedDurationSec
        +Integer requiredDurationSec
        +LocalDateTime startedAt
        +LocalDateTime completedAt
        +LocalDateTime createdAt
        +LocalDateTime updatedAt
    }
    class LearningCardDTO {
        +Long id
        +String title
        +String difficulty
        +Integer status
        +Long chapterId
        +String chapterName
        +Integer requiredDurationSec
        +String learningStatus
        +Integer accumulatedDurationSec
        +List~Long~ knowledgePointIds
    }
    class ChapterDTO {
        +Long id
        +String name
        +String description
        +Integer sort
        +Integer status
    }
    class LearningRecordDTO {
        +Long id
        +Long cardId
        +Long chapterId
        +String status
        +Integer accumulatedDurationSec
        +Integer requiredDurationSec
        +LocalDateTime startedAt
        +LocalDateTime completedAt
    }
    class GlobalProgressVO {
        +Integer totalCards
        +Integer doneCards
        +Integer percent
        +Integer totalChapters
        +Integer unlockedChapters
    }
    class ChapterProgressVO {
        +Long chapterId
        +String chapterName
        +Integer sort
        +Integer totalCards
        +Integer doneCards
        +Integer percent
        +Boolean isUnlocked
    }
    class ChapterService {
        +list() List~ChapterDTO~
        +create(req) ChapterDTO
        +update(id, req) ChapterDTO
        +delete(id) void
    }
    class LearningRecordService {
        +startOrResume(cardId, userId) LearningRecord
        +accumulate(recordId, deltaSec) LearningRecord
        +complete(recordId) LearningRecord
        +getStatus(cardId, userId) LearningStatus
    }
    class ProgressService {
        +globalProgress(userId) GlobalProgressVO
        +chapterProgress(userId) List~ChapterProgressVO~
    }
    LearningCard "0..*" --> "1" Chapter : chapterId
    LearningRecord "*" --> "1" LearningCard : cardId
    LearningRecord "*" --> "1" Chapter : chapterId
    LearningRecord "*" --> "1" User : userId
```

**接口签名（设计级，无实现体）**
- `ChapterController` `@RequestMapping("/api/chapters")`：`GET /`（list，权限 `chapter:list`）、`POST /`（create，`chapter:add`）、`PUT /{id}`（update，`chapter:update`）、`DELETE /{id}`（delete，`chapter:delete`）。
- `LearningRecordController` `@RequestMapping("/api/learning")`：`POST /start`（入参 cardId，返回 `LearningRecordDTO`，`@SaCheckLogin`）、`POST /heartbeat`（入参 recordId+deltaSec，`@SaCheckLogin`）、`POST /complete`（入参 recordId，`@SaCheckLogin`）。
- `ProgressController` `@RequestMapping("/api/progress")`：`GET /`（返回 `GlobalProgressVO` + `List<ChapterProgressVO>`，`@SaCheckLogin`）。
- `LearningCardController` 扩展：`GET /api/cards` 增加可选 `chapterId` 筛选参数；DTO 返回 `chapterId/chapterName/requiredDurationSec/learningStatus/accumulatedDurationSec`（learningStatus 取当前登录用户对该卡的记录状态）。

### 5. 程序调用流程（Mermaid sequenceDiagram）

**流程一：卡片学习 → 计时 → 标记完成 → 进度更新 → 解锁下一章**
```mermaid
sequenceDiagram
    actor User
    participant FE as 前端(学习弹窗)
    participant RC as LearningRecordController
    participant RS as LearningRecordService
    participant RM as LearningRecordMapper
    participant PS as ProgressService
    User->>FE: 打开卡片学习弹窗
    FE->>RC: POST /api/learning/start {cardId}
    RC->>RS: startOrResume(cardId, userId)
    RS->>RM: selectByCardAndUser(cardId, userId)
    alt 已有记录
        RM-->>RS: LearningRecord(status=LEARNING)
    else 无记录
        RS->>RM: insert(新记录, status=LEARNING, startedAt=now)
    end
    RS-->>RC: LearningRecord(accumulatedDurationSec, requiredDurationSec)
    RC-->>FE: 返回记录 + 要求时长
    loop 每 5s 心跳(页面可见时)
        FE->>RC: POST /api/learning/heartbeat {recordId, deltaSec}
        RC->>RS: accumulate(recordId, deltaSec)
        RS->>RM: accumulated_duration_sec += delta
        RS->>RS: accumulated >= required ? 置 DONE, completedAt=now
        RS-->>RC: LearningRecord
        RC-->>FE: 进行中 / 已学完
    end
    FE->>RC: POST /api/learning/complete {recordId}
    RC->>RS: complete(recordId)
    RS->>RM: 置 DONE, completedAt=now
    RS->>PS: 计算本章是否全部 DONE(解锁判定)
    PS-->>FE: 刷新进度 GET /api/progress
```

**流程二：卡片列表加载 → 展示进度与解锁态**
```mermaid
sequenceDiagram
    actor User
    participant FE as 前端(卡片页)
    participant ChC as ChapterController
    participant CC as LearningCardController
    participant PC as ProgressController
    participant PS as ProgressService
    User->>FE: 进入学习卡片页
    FE->>ChC: GET /api/chapters
    ChC-->>FE: 有序章节列表(sort 升序)
    FE->>CC: GET /api/cards?chapterId=&difficulty=&tag=
    CC-->>FE: 卡片列表(含 chapterId, requiredDurationSec, learningStatus)
    FE->>PC: GET /api/progress
    PC->>PS: globalProgress(userId)
    PC->>PS: chapterProgress(userId)
    PS-->>PC: GlobalProgressVO + List~ChapterProgressVO~(isUnlocked)
    PC-->>FE: 进度与解锁态
    FE->>FE: 渲染全局进度条 + 章节进度 + 锁定章节禁用
```

### 6. 待明确事项（已全部与产品确认，结论如下）

1. **推荐方案是否全部采纳**：【已确认】4 项推荐方案全部采纳——时长语义（requiredDurationSec 作为"要求学习时长"字段）、扁平有序章节（chapter 单表 + sort 升序）、前章全完成解锁下一章、全局 + 章节双维度进度展示。
2. **Chapter 作用域**：【已确认】采用全局共享课程体系，无 user_id；字段最终清单为 `id / name / description / sort / status / createdAt / updatedAt`（明确去除 created_by），与 `learning_card` 全局可见保持一致。
3. **learning_record 重复学习**：【已确认】同 `(user_id, card_id)` 唯一记录，累计叠加时长，达标即置 DONE，不回退（再次学习仅继续累加，不重置已完成状态）。
4. **卡片必填章节**：【已确认】`chapterId` 可空；未分配章节的卡片 UI 显示"未分配"，不计入任何章节进度，但仍计入全局进度分母（全局分母 = 全部 status=1 卡片，含 chapterId 为 NULL 者）。
5. **章节删除约束**：【已确认】含卡片的章节禁止删除（抛 BusinessException）；空章节允许删除。
6. **前端计时细节**：【已确认】心跳间隔 5s；页面切后台/隐藏（监听 `visibilitychange`）暂停计时、回到前台恢复；未达标提前关闭弹窗保留 LEARNING 记录（下次续学继续累计）。
7. **全局进度分母**：【已确认】取"全部 status=1 卡片"（含 chapterId 为 NULL 的未分配卡片）；不按"已解锁章节内卡片"缩窄分母。
8. **权限授权范围**：【已确认】`learning:study` / `learning:progress` 必须授权全部学生/普通学员角色（学习为核心刚需）；进度端点返回当前登录用户自身数据（用户隔离，userId = 当前登录用户）；`chapter:*` 仅授权 super-admin（管理操作）；管理员站点级聚合统计为独立需求，本次不纳入 scope。

---

## Part B：任务分解

### 7. 依赖包列表

**无需新增任何第三方依赖。** 进度计算、解锁判定均为简单聚合（COUNT/比较），用 MyBatis-Plus `QueryWrapper` + `selectCount` 即可，不引入额外库。前端沿用现有 naive-ui / dayjs / requestClient。

### 8. 任务列表（有序，含依赖与优先级）

> 说明：按团队负责人要求采用细粒度任务（T1–T9），便于工程师逐步执行；默认推荐方案已采纳。

**T1｜数据库变更脚本（建表 / 改表 / 权限种子）**
- 源文件：`SQL/10_chapter_learning.sql`（新增）
- 依赖：无
- 优先级：P0
- 内容：执行第 2 节全部 SQL（learning_card ALTER、chapter / learning_record 建表、权限码种子）。授权规则（产品确认）：`chapter:*` 仅授权 super-admin；`learning:study` / `learning:progress` 授权全部角色（含普通学员）。幂等，可重复执行。

**T2｜Chapter 后端模块（CRUD）**
- 源文件：`entity/Chapter.java`、`mapper/ChapterMapper.java`、`service/ChapterService.java`、`service/impl/ChapterServiceImpl.java`、`web/controller/ChapterController.java`、`web/dto/ChapterDTO.java`、`web/dto/ChapterCreateRequest.java`、`web/dto/ChapterUpdateRequest.java`
- 依赖：T1
- 优先级：P0
- 内容：章节增删改查 + 列表按 `sort` 升序；删除含卡片时抛 `BusinessException`；权限 `chapter:list/add/update/delete`。

**T3｜LearningRecord 后端模块（计时 / 完成 / 解锁核心）**
- 源文件：`entity/LearningRecord.java`、`common/enums/LearningStatus.java`、`mapper/LearningRecordMapper.java`、`service/LearningRecordService.java`、`service/impl/LearningRecordServiceImpl.java`、`web/controller/LearningRecordController.java`、`web/dto/LearningRecordDTO.java`
- 依赖：T1
- 优先级：P0
- 内容：`startOrResume` / `accumulate`（累加并达标置 DONE）/ `complete` / `getStatus`；`(user_id, card_id)` 唯一；端点 `@SaCheckLogin`；解锁判定方法供 T5 复用。

**T4｜LearningCard 扩展（章节 / 时长字段 + 校验 + DataInitializer）**
- 源文件：`entity/LearningCard.java`、`web/dto/LearningCardDTO.java`、`web/dto/LearningCardCreateRequest.java`、`web/dto/LearningCardUpdateRequest.java`、`service/impl/LearningCardServiceImpl.java`、`mapper/LearningCardMapper.java`（可选）、`startup/DataInitializer.java`
- 依赖：T1、T2
- 优先级：P0
- 内容：实体加 `chapterId`/`requiredDurationSec`；Request 加 `@Min(15)` 校验（服务端，<15 抛 `BusinessException`）；`toDTO` 关联 `chapterName` 与当前用户 `learningStatus`；`GET /api/cards` 支持 `chapterId` 筛选；`DataInitializer.ensureTablesExist()` 同步补表/列，保证全新库一致。

**T5｜进度聚合接口（全局 + 章节进度 + 解锁态）**
- 源文件：`service/ProgressService.java`、`service/impl/ProgressServiceImpl.java`、`web/controller/ProgressController.java`、`web/dto/GlobalProgressVO.java`、`web/dto/ChapterProgressVO.java`
- 依赖：T2、T3
- 优先级：P1
- 内容：`globalProgress`（全部启用卡 done/total + 解锁章节数）、`chapterProgress`（每章 done/total + `isUnlocked` 派生计算）；仅统计 `status=1`；`GET /api/progress` 返回聚合结果。

**T6｜前端章节管理页**
- 源文件：`api/system/chapter.ts`、`views/system/chapter/index.vue`、`router/routes/modules/shellforge.ts`
- 依赖：T2
- 优先级：P1
- 内容：章节列表（sort 升序）、新增/编辑弹窗（`preset="dialog"`）、删除确认；在 `shellforge.ts` 注册 `/chapters` 路由（注意：当前实际路由文件为 `shellforge.ts`，非 PRD 所述 `system.ts`）。

**T7｜前端卡片页扩展（章节 / 时长字段 + 进度条 + 锁定态）**
- 源文件：`api/system/card.ts`、`views/system/card/index.vue`
- 依赖：T4、T5
- 优先级：P1
- 内容：卡片筛选加章节下拉；表单加「章节」「要求时长(秒, ≥15)」字段；卡片页顶部全局进度条 + 章节维度进度；未解锁章节 UI 禁用；类型补 `chapterId`/`requiredDurationSec`/`learningStatus`。

**T8｜前端学习弹窗（计时 + 标记完成）**
- 源文件：`api/system/learning.ts`、`views/system/card/StudyDialog.vue`
- 依赖：T3
- 优先级：P1
- 内容：打开卡片拉 `/api/learning/start`；页面可见（`document.visibilityState === 'visible'`）时每 5s 心跳 `/api/learning/heartbeat`；监听 `visibilitychange`，切后台/隐藏即暂停计时、回到前台恢复；达标或主动关闭调 `/api/learning/complete`（提前关闭也保留 LEARNING 记录，下次续学累计）；实时显示累计时长 vs 要求时长；naive-ui 组件走全局注册，弹窗 `preset="dialog"`。

**T9｜联调验证**
- 源文件：无新增（验证清单）
- 依赖：T5、T6、T7、T8
- 优先级：P2
- 内容：建表脚本执行验证；章节 CRUD；卡片建/编带章节与时长校验（<15 拦截）；学习计时达标标记 DONE；前章全完成自动解锁下一章；进度条与锁定态正确；权限码生效（`chapter:*` 仅 super-admin 可见/可用，`learning:study`/`learning:progress` 全部学员角色可用）；进度端点返回当前登录用户自身数据（用户隔离，非站点聚合）。

### 9. 共享知识（跨文件约定）

- **状态枚举**：`LearningStatus` = {LEARNING, DONE}（后端枚举，DB 存字符串）；`Chapter.status` / `LearningCard.status` = 1 启用 / 0 禁用。
- **时长校验**：`requiredDurationSec >= 15`，创建/编辑 `@Min(15)` + `BusinessException`（code=VALIDATION_ERROR）。
- **章节排序与解锁**：`sort` 升序；第 1 章恒解锁；第 N 章解锁 ⟺ 第 N-1 章全部 `status=1` 卡片均有 DONE 记录。`isUnlocked` 为读取时派生，不落库。
- **进度计算**：仅统计 `status=1` 的卡片/章节；`percent = round(done/total*100)`；无卡片的章节 percent=0 且锁定。
- **前端约定**：naive-ui 组件经 `src/adapter/naive-components.ts` 全局注册，**页面勿手动 `import n-*`**；组件需用 `import * as NaiveUI from 'naive-ui'` 命名空间导入（Vite8/Rolldown，`具名根入口导入会报 MISSING_EXPORT`）；弹窗统一 `preset="dialog"` + `positive-text`/`negative-text` + `@positive-click`/`@negative-click`；API 用 `requestClient`（`#/api/request`），新增 API 文件放 `src/api/system/`。
- **前端计时细节（产品确认）**：心跳间隔 5s；监听 `visibilitychange`，`document.hidden === true` 时暂停计时、回到 `visible` 恢复；未达标提前关闭弹窗保留 LEARNING 记录（下次续学累计），不删除。
- **权限码命名与授权（产品确认）**：`chapter:list/add/update/delete`（章节管理，端点 `@SaCheckPermission`，仅 super-admin 授权）；`learning:study` / `learning:progress`（学习/进度，端点仅 `@SaCheckLogin`，权限码须授权全部学员角色）；进度端点返回当前登录用户自身数据（用户隔离：userId = 当前登录用户，非站点级聚合）；管理员站点级统计为独立需求，本次不纳入。
- **路由注册**：新增页面在 `src/router/routes/modules/shellforge.ts` 注册（当前实际文件为 `shellforge.ts`，PRD 所述 `system.ts` 已不存在/合并）。
- **已知现状差异（非本次范围）**：前端 `card.ts` / `index.vue` 已引用 `bgColor` 字段，但后端 `LearningCard` 实体/DTO 无该字段；本次不处理，后端只新增 `chapterId` / `requiredDurationSec`，避免混淆。

### 10. 任务依赖图（Mermaid graph）

```mermaid
graph TD
    T1[T1 数据库变更SQL]
    T2[T2 Chapter后端]
    T3[T3 LearningRecord后端]
    T4[T4 LearningCard扩展]
    T5[T5 进度聚合接口]
    T6[T6 前端章节页]
    T7[T7 前端卡片页扩展]
    T8[T8 前端学习弹窗]
    T9[T9 联调验证]

    T1 --> T2
    T1 --> T3
    T1 --> T4
    T2 --> T4
    T2 --> T5
    T3 --> T5
    T2 --> T6
    T4 --> T7
    T5 --> T7
    T3 --> T8
    T5 --> T9
    T6 --> T9
    T7 --> T9
    T8 --> T9
```
