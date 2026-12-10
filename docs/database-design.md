# FindBack 数据库设计

## 存储与初始化

应用从项目根目录启动时使用 `data/findback.db`。可用 JVM 参数 `-Dfindback.db.path=路径` 指向另一个文件。测试直接将各自的 JUnit 临时路径传给 `DatabaseUtil`。数据库文件、SQLite 辅助文件、构建产物和项目内 Maven 缓存均由 Git 忽略。

`Main` 在创建 Swing 窗口前初始化数据库。`DatabaseUtil` 为每个新连接设置 `PRAGMA foreign_keys = ON`。`DatabaseInitializer` 读取 UTF-8 的 [schema.sql](../src/main/resources/schema.sql)，在事务中执行建表、建索引和创建触发器的语句。脚本使用 `IF NOT EXISTS`，可重复执行，初始化过程保留已有记录。

主键使用 SQLite 的 `INTEGER PRIMARY KEY`，新增记录时由数据库分配编号。DAO 返回生成的编号；Java 新实体可用 `0` 表示尚未保存。外键使用 SQLite 默认的引用限制。日期以 `LocalDate` 表示，时间以 `LocalDateTime` 表示，两者按 ISO 格式写入 `TEXT`，时间字段以应用使用的本地时间解释。

## ER 图

```mermaid
erDiagram
    USERS ||--o{ ITEMS : "发布"
    USERS ||--o{ CLAIMS : "申请"
    USERS |o--o{ CLAIMS : "审核"
    ITEMS ||--o{ CLAIMS : "被认领"
    ITEMS |o--o{ CLAIMS : "关联寻物"
    USERS ||--o{ NOTIFICATIONS : "接收"
    USERS ||--o{ OPERATION_LOGS : "执行"

    USERS {
        INTEGER id PK
        TEXT student_number UK
        TEXT username UK
        TEXT role
        TEXT status
    }
    ITEMS {
        INTEGER id PK
        INTEGER publisher_id FK
        TEXT type
        TEXT category
        TEXT status
        TEXT event_date
    }
    CLAIMS {
        INTEGER id PK
        INTEGER item_id FK
        INTEGER applicant_id FK
        INTEGER lost_item_id FK
        INTEGER reviewer_id FK
        TEXT status
    }
    NOTIFICATIONS {
        INTEGER id PK
        INTEGER user_id FK
        TEXT type
        INTEGER is_read
    }
    OPERATION_LOGS {
        INTEGER id PK
        INTEGER operator_id FK
        TEXT operation_type
        TEXT created_at
    }
```

## 字段与约束

除显式标注可空的字段外，列均要求有值。用户名、学号按原文本比较，分别保证唯一。

| 表 | 字段 | 设计 |
| --- | --- | --- |
| `users` | `id`、`student_number`、`username` | 主键、唯一学号、唯一用户名。管理员学号可空 |
| | `password_hash`、`password_salt` | Base64 编码的 PBKDF2 哈希和随机盐 |
| | `role`、`nickname`、`contact`、`status`、`created_at` | 账号角色、昵称、联系方式、状态、注册时间。联系方式可空 |
| `items` | `id`、`publisher_id`、`type` | 主键、发布者外键、寻物或招领类型。保存后类型固定 |
| | `name`、`category`、`location`、`event_date`、`description` | 名称、类别、地点、事件日期、公开描述 |
| | `verification_detail`、`image_path` | 内部验证特征和图片路径，均可空 |
| | `status`、`created_at`、`updated_at` | 处理状态、发布时间、更新时间 |
| `claims` | `id`、`item_id`、`applicant_id` | 主键、招领启事外键、申请人外键 |
| | `lost_item_id`、`evidence`、`status` | 可选寻物启事外键、认领凭据、申请状态 |
| | `review_note`、`reviewer_id`、`created_at`、`reviewed_at` | 审核意见、审核人员外键、申请时间、审核时间。审核意见、人员和时间可空 |
| `notifications` | `id`、`user_id`、`title`、`content`、`type` | 主键、接收者外键、通知标题、正文、通知类型 |
| | `is_read`、`created_at` | 已读标记和创建时间，已读标记只允许 0 或 1，默认 0 |
| `operation_logs` | `id`、`operator_id`、`operation_type`、`description`、`created_at` | 主键、操作者外键、操作类型、描述、操作时间 |

认领申请的 `item_id` 必须指向 `FOUND`，非空的 `lost_item_id` 必须指向 `LOST`。触发器在插入和修改引用时执行类型检查，外键负责校验引用对象存在。

物品索引覆盖发布者历史和公开状态、类别、日期等筛选条件。认领索引覆盖物品、申请人、关联寻物启事和审核人。通知与操作日志分别按接收者、操作者和时间建立索引。

## 枚举与查询范围

数据库存储 Java 枚举的 `name()`，以 `CHECK` 拒绝未定义的值。界面可用枚举的 `getLabel()` 显示中文。

| Java 枚举 | 数据库值及含义 |
| --- | --- |
| `UserRole` | `STUDENT` 学生，`ADMIN` 管理员 |
| `UserStatus` | `ACTIVE` 正常，`DISABLED` 停用 |
| `ItemType` | `LOST` 寻物，`FOUND` 招领 |
| `ItemCategory` | `ELECTRONICS` 电子产品，`ID_CARDS` 证件卡片，`STUDY_SUPPLIES` 学习用品，`DAILY_NECESSITIES` 生活用品，`CLOTHING_ACCESSORIES` 衣物饰品，`KEYS` 钥匙，`OTHER` 其他物品 |
| `ItemStatus` | `PENDING_REVIEW` 待审核，`PUBLISHED` 已发布，`CLAIM_VERIFYING` 认领核实中，`RECOVERED` 已找回，`REJECTED` 已驳回，`CLOSED` 已关闭 |
| `ClaimStatus` | `PENDING_REVIEW` 待审核，`APPROVED` 审核通过，`REJECTED` 审核驳回，`RETURNED` 已归还，`WITHDRAWN` 已撤销 |
| `NotificationType` | `SYSTEM` 系统通知，`ITEM_REVIEW` 物品审核，`CLAIM_REVIEW` 认领审核，`RETURN_CONFIRMATION` 归还确认 |

公开物品查询只展示已发布、认领核实中和已找回的记录。物品名称和公开描述可按关键词查询，也可按类型、类别、状态、地点和日期区间筛选。日期区间包含两端。发布者历史包含其各状态记录，使用同样的展示字段。

## 核心实体类图

```mermaid
classDiagram
    class User {
        <<abstract>>
        -long id
        -String username
        -UserStatus status
        +getRole() UserRole
        +canReviewSubmissions() boolean
    }
    class Student {
        +getRole() UserRole
    }
    class Admin {
        +getRole() UserRole
        +canReviewSubmissions() boolean
    }
    class Item {
        <<abstract>>
        -long id
        -long publisherId
        -LocalDate eventDate
        -ItemStatus status
        +getType() ItemType
        +supportsClaims() boolean
    }
    class LostItem {
        +getType() ItemType
    }
    class FoundItem {
        +getType() ItemType
        +supportsClaims() boolean
    }
    class ClaimRequest {
        -long itemId
        -long applicantId
        -Long lostItemId
        -Long reviewerId
        -ClaimStatus status
    }
    class Notification {
        -long userId
        -NotificationType type
        -boolean read
    }
    class OperationLog {
        -long operatorId
        -String operationType
        -LocalDateTime createdAt
    }
    User <|-- Student
    User <|-- Admin
    Item <|-- LostItem
    Item <|-- FoundItem
    Item ..> User : publisherId
    ClaimRequest ..> FoundItem : itemId
    ClaimRequest ..> LostItem : lostItemId
    ClaimRequest ..> User : applicantId and reviewerId
    Notification ..> User : userId
    OperationLog ..> User : operatorId
```

DAO 根据角色和物品类型还原具体子类。调用者可通过父类引用查询是否具备审核能力或是否支持认领。停用的管理员无法通过实体上的审核能力检查，具体审核流程和访问授权留给服务层。

## DAO 与事务

- 五个 DAO 接口对应五张表，`dao.sqlite` 提供 JDBC 实现。查询条件与写入值由 `PreparedStatement` 绑定，连接、语句和结果集由 try-with-resources 管理。JDBC 异常由 `DataAccessException` 保留原始原因。
- `ItemDao.findPublicById`、`searchPublic` 和 `findByPublisherId` 的 SQL 只选取 `ItemSummary` 需要的字段。内部核验通过 `findInternalById` 取出完整实体。账号凭据和联系方式的访问器供内部认证、持久化或账号资料管理使用。
- DAO 默认按操作打开连接。`DatabaseUtil.inTransaction` 将同一连接交给回调；`ItemDao` 和 `ClaimDao` 的连接参数重载可在其中一起更新状态。回调正常结束则提交，SQLException 或运行时错误触发回滚。更新方法返回 `false` 表示记录未匹配，需要所有记录均已更新的调用方应检查结果，并在不满足条件时终止事务。
- `PasswordUtil` 使用 `SecureRandom` 生成 16 字节盐，执行 600,000 次 `PBKDF2WithHmacSHA256` 并生成 32 字节哈希。校验时用保存的盐重新派生，通过 `MessageDigest.isEqual` 比较哈希。应用初始化仅建立数据库结构。

## 开发验证与当前边界

本机沿用第一阶段的 IntelliJ 内置 Maven 3.9.16、JDK 21.0.7 和项目内 `.maven-cache/` 完成离线构建。原有 Windows 沙箱对 Java 工具的依赖 JAR 访问有限制，实际构建使用授权执行，仍将构建产物和测试临时文件留在项目内。Maven 编译目标为 Java 17。

当前脚本覆盖初次建库与重复初始化。后续表结构演进需要版本化迁移。账号认证、访问授权、认领状态流转校验及公开列表分页留待业务开发阶段完成。
