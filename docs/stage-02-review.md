# FindBack 第一、第二阶段最终验收报告

验收日期为 2026 年 12 月 3 日，时间以北京时间为准。

**结论**

第二阶段验收通过，可以进入第三阶段

本次验收检查了现有源码、SQLite 结构、Maven 构建产物及最近一次 Surefire 报告。编译、单元测试和桌面启动结果引用此前已完成的执行记录。此次只读核对未重复运行这些检查，交付内容为本报告。

## 1. 分阶段验收

| 阶段 | 验收项目 | 结果与依据 |
| --- | --- | --- |
| 第一阶段 | 项目骨架、Java 17 编译目标、入口及主题 | 分层目录、Maven 配置、应用配置和 FlatLaf 初始化齐全。此前桌面验证已检查窗口打开、按钮状态反馈及 `740 × 430` 最小尺寸下的布局。最近一轮报告中的配置及主题测试共 3 项，全部通过 |
| 第二阶段 | 数据库、实体、DAO 及密码工具 | 只读查询确认运行库与 `schema.sql` 的表、显式索引及触发器定义一致。最近一轮报告中的 SQLite 与密码测试共 16 项，全部通过 |
| 两个阶段 | 启动流程与运行文件 | 第二阶段已有桌面启动记录显示 Maven 打开窗口，并根据 `findback.db.path` 初始化独立 SQLite 文件，窗口关闭后进程返回 `0`。本次用 `git check-ignore` 核实 `.maven-cache/`、`data/` 和 `target/` 的忽略规则 |

## 2. 当前项目目录

源码、资源、测试和文档列到文件级。Git 元数据、Maven 依赖缓存及可再生成的编译目录按用途列出。

```text
FindBack/
├── .git/
├── .gitignore
├── .idea/
│   ├── .gitignore
│   ├── compiler.xml
│   ├── encodings.xml
│   ├── jarRepositories.xml
│   ├── misc.xml
│   ├── vcs.xml
│   └── workspace.xml
├── .maven-cache/
├── .mvn/
├── AGENTS.md
├── README.md
├── pom.xml
├── data/
│   └── findback.db
├── docs/
│   ├── database-design.md
│   └── stage-02-review.md
├── src/
│   ├── main/
│   │   ├── java/com/findback/
│   │   │   ├── Main.java
│   │   │   ├── config/
│   │   │   │   └── AppConfig.java
│   │   │   ├── dao/
│   │   │   │   ├── ClaimDao.java
│   │   │   │   ├── ItemDao.java
│   │   │   │   ├── NotificationDao.java
│   │   │   │   ├── OperationLogDao.java
│   │   │   │   ├── UserDao.java
│   │   │   │   ├── package-info.java
│   │   │   │   └── sqlite/
│   │   │   │       ├── SQLiteClaimDao.java
│   │   │   │       ├── SQLiteDao.java
│   │   │   │       ├── SQLiteItemDao.java
│   │   │   │       ├── SQLiteNotificationDao.java
│   │   │   │       ├── SQLiteOperationLogDao.java
│   │   │   │       └── SQLiteUserDao.java
│   │   │   ├── exception/
│   │   │   │   ├── DataAccessException.java
│   │   │   │   └── package-info.java
│   │   │   ├── model/
│   │   │   │   ├── Admin.java
│   │   │   │   ├── ClaimRequest.java
│   │   │   │   ├── ClaimStatus.java
│   │   │   │   ├── FoundItem.java
│   │   │   │   ├── Item.java
│   │   │   │   ├── ItemCategory.java
│   │   │   │   ├── ItemSearchCriteria.java
│   │   │   │   ├── ItemStatus.java
│   │   │   │   ├── ItemSummary.java
│   │   │   │   ├── ItemType.java
│   │   │   │   ├── LostItem.java
│   │   │   │   ├── Notification.java
│   │   │   │   ├── NotificationType.java
│   │   │   │   ├── OperationLog.java
│   │   │   │   ├── Student.java
│   │   │   │   ├── User.java
│   │   │   │   ├── UserRole.java
│   │   │   │   ├── UserStatus.java
│   │   │   │   └── package-info.java
│   │   │   ├── service/
│   │   │   │   └── package-info.java
│   │   │   ├── ui/
│   │   │   │   ├── StartupWindow.java
│   │   │   │   └── ThemeManager.java
│   │   │   └── util/
│   │   │       ├── DatabaseInitializer.java
│   │   │       ├── DatabaseUtil.java
│   │   │       ├── PasswordUtil.java
│   │   │       └── package-info.java
│   │   └── resources/
│   │       ├── findback.properties
│   │       ├── icons/.gitkeep
│   │       ├── images/.gitkeep
│   │       └── schema.sql
│   └── test/java/com/findback/
│       ├── config/AppConfigTest.java
│       ├── dao/sqlite/SQLitePersistenceTest.java
│       ├── ui/ThemeManagerTest.java
│       └── util/PasswordUtilTest.java
└── target/
    ├── classes/
    ├── generated-sources/
    ├── generated-test-sources/
    ├── gui-phase2-776ad7c14b344abb999587298974baaa/
    ├── maven-archiver/
    ├── maven-status/
    ├── surefire-reports/
    ├── test-classes/
    ├── findback-1.0-SNAPSHOT.jar
    └── sqlite-3.50.3.0-261b9144-0419-4c9d-beb0-69bbf150eba8-sqlitejdbc.dll
```

## 3. 实体、继承和接口

| 类型 | 已实现的类及职责 |
| --- | --- |
| 账号实体 | 抽象类 `User` 封装账号资料。其子类 `Student` 和 `Admin` 提供各自角色，`Admin` 根据账号状态判断是否具备审核能力 |
| 物品实体 | 抽象类 `Item` 封装物品字段。其子类 `LostItem` 和 `FoundItem` 提供各自类型，`FoundItem` 支持认领 |
| 独立实体 | `ClaimRequest` 保存申请及审核记录，`Notification` 保存通知及已读状态，`OperationLog` 保存追加式操作日志 |
| 查询模型 | `ItemSearchCriteria` 保存可选查询条件，`ItemSummary` 保存公开展示字段 |
| 枚举 | `UserRole`、`UserStatus`、`ItemType`、`ItemCategory`、`ItemStatus`、`ClaimStatus`、`NotificationType` |

| DAO 接口 | 实现类 | 已实现的能力 |
| --- | --- | --- |
| `UserDao` | `SQLiteUserDao` | 新增、按编号或用户名或学号查找、更新账号资料 |
| `ItemDao` | `SQLiteItemDao` | 新增、公开详情、内部详情、多条件搜索、发布历史、更新资料及状态 |
| `ClaimDao` | `SQLiteClaimDao` | 新增、按申请编号或物品或申请人查询、更新审核记录及状态 |
| `NotificationDao` | `SQLiteNotificationDao` | 新增、查询指定接收者的通知、为该接收者标记已读 |
| `OperationLogDao` | `SQLiteOperationLogDao` | 新增、查询全部或指定操作者的日志 |

五个 SQLite 实现继承 `SQLiteDao`，复用连接生命周期、可空编号处理和异常转换。`DatabaseUtil.SqlWork<T>` 是连接及事务回调使用的泛型函数式接口。界面的 `StartupWindow` 继承 `JFrame`，其内部 `SearchMark` 实现 Swing 的 `Icon` 接口。

## 4. 数据库结构

本次以只读方式查看 `data/findback.db` 的 `sqlite_schema` 定义及外键元数据，确认五张表、八个显式索引和三个触发器与脚本一致。数据库文件大小和修改时间核对前后相同。

| 表 | 作用及关联 |
| --- | --- |
| `users` | 账号、密码哈希和盐、角色及状态。用户名与学号各自唯一，管理员学号可空 |
| `items` | 寻物及招领信息，`publisher_id` 引用 `users.id` |
| `claims` | 认领和审核记录。`item_id`、`lost_item_id` 引用 `items.id`，`applicant_id`、`reviewer_id` 引用 `users.id`。关联寻物启事及审核人可空 |
| `notifications` | 用户通知，`user_id` 引用 `users.id` |
| `operation_logs` | 操作日志，`operator_id` 引用 `users.id` |

`DatabaseUtil` 每次打开连接都启用外键。`DatabaseInitializer` 在事务中执行脚本，可重复初始化并保留已有记录。认领触发器限制目标为招领启事，限制可选关联对象为寻物启事。字段字典、状态定义及 Mermaid ER 图和实体类图见 [数据库设计](database-design.md)。[建表脚本](../src/main/resources/schema.sql)

## 5. Maven 编译和测试结果

最近一次完整构建于 **2026-12-03 14:27:02** 结束。已有控制台记录显示 Maven 3.9.16 使用 JDK 21.0.7 和项目内缓存离线执行 `clean verify`，结果为 **BUILD SUCCESS**。该轮编译了 42 个主源码文件及 4 个测试源码文件。

本次直接读取现有 JAR，确认包含 48 个 `.class`，字节码主版本均为 `61`，与 `pom.xml` 的 Java 17 编译目标一致。JAR 内的 `schema.sql` 与当前源码完全一致。当前构建输入的最新修改时间早于该轮报告，四份报告列出的 19 个测试方法均与当前测试源码对应。实际执行环境为 JDK 21.0.7。

| Surefire 测试类 | 总数 | 通过 | 失败 | 错误 | 跳过 |
| --- | ---: | ---: | ---: | ---: | ---: |
| `AppConfigTest` | 2 | 2 | 0 | 0 | 0 |
| `SQLitePersistenceTest` | 13 | 13 | 0 | 0 | 0 |
| `ThemeManagerTest` | 1 | 1 | 0 | 0 | 0 |
| `PasswordUtilTest` | 3 | 3 | 0 | 0 | 0 |
| **合计** | **19** | **19** | **0** | **0** | **0** |

SQLite 测试覆盖建库及重复初始化、用户和物品的持久化、唯一与外键约束、子类还原、公开字段隔离、认领审核、事务提交及回滚、通知和日志。Surefire XML 记录测试临时目录为项目内的 `target/`，数据库用例通过 `@TempDir` 为各用例分配临时路径。

## 6. Java 课程知识点及源码位置

| 知识点 | 实例和源码 |
| --- | --- |
| 封装、构造方法、抽象类和继承 | `User`、`Item` 的公共字段在父类封装，子类通过构造方法初始化。[User.java](../src/main/java/com/findback/model/User.java#L7) · [Item.java](../src/main/java/com/findback/model/Item.java#L8) |
| 重写与多态 | `Admin` 重写审核能力，`FoundItem` 重写认领能力。DAO 由角色或类型还原具体子类，以父类类型返回。[Admin.java](../src/main/java/com/findback/model/Admin.java#L6) · [FoundItem.java](../src/main/java/com/findback/model/FoundItem.java#L7) · [SQLiteUserDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteUserDao.java#L109) · [SQLiteItemDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteItemDao.java#L193) |
| 接口、泛型、Optional 和集合 | DAO 接口定义数据访问契约，`Optional` 表示单条查询可能没有结果，`List` 表示多条结果，泛型回调传递查询或事务返回值。[ItemDao.java](../src/main/java/com/findback/dao/ItemDao.java#L13) · [DatabaseUtil.java](../src/main/java/com/findback/util/DatabaseUtil.java#L66) |
| 枚举、记录类与日期时间 | 枚举定义状态，`record` 表示只读展示模型，`LocalDate` 与 `LocalDateTime` 表示日期和时间。[ItemStatus.java](../src/main/java/com/findback/model/ItemStatus.java#L4) · [ItemSummary.java](../src/main/java/com/findback/model/ItemSummary.java#L7) |
| JDBC、参数绑定及资源管理 | DAO 使用 `PreparedStatement` 绑定筛选值，以 try-with-resources 管理连接、语句和结果集。[SQLiteItemDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteItemDao.java#L84) · [SQLiteDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteDao.java#L21) |
| 事务、自定义异常及异常链 | 共享 SQLite 连接上的认领和物品更新可以一起提交或回滚，`DataAccessException` 保留底层原因。[DatabaseUtil.java](../src/main/java/com/findback/util/DatabaseUtil.java#L45) · [DataAccessException.java](../src/main/java/com/findback/exception/DataAccessException.java#L4) |
| Swing 事件派发线程与监听器 | 在事件派发线程装载 FlatLaf、创建窗口，按钮监听器更新状态文字。[Main.java](../src/main/java/com/findback/Main.java#L15) · [StartupWindow.java](../src/main/java/com/findback/ui/StartupWindow.java#L88) |
| Java 标准库密码处理 | `SecureRandom`、PBKDF2 和 `MessageDigest.isEqual` 分别完成盐值生成、密码派生和哈希比较。[PasswordUtil.java](../src/main/java/com/findback/util/PasswordUtil.java#L12) |
| JUnit 5 与测试隔离 | 用 `@TempDir` 和 `@BeforeEach` 给用例提供独立的数据库文件，并验证状态联动和回滚。[SQLitePersistenceTest.java](../src/test/java/com/findback/dao/sqlite/SQLitePersistenceTest.java#L60) |

## 7. 下一阶段的衔接事项

未发现阻塞第三阶段开发的问题。以下事项应在使用现有接口或演进表结构时纳入设计。

- `service` 目前只有包说明。认证、角色权限及状态流转规则由后续服务层负责。公开页面应使用 `ItemSummary`，完整实体的隐藏特征、密码凭据和联系方式仅供对应的内部流程使用。
- 审核申请和更新物品状态可以共用事务。DAO 更新返回 `false` 时表示目标记录未匹配，要求两项都更新的调用方需要检查结果，失败时终止事务。
- 当前脚本支持首次建库及重复初始化。后续如需修改已存在的表，应设计版本化迁移，以保留已有用户数据。
- 当前 PowerShell 的 `PATH` 未包含 Maven 和 Git。本机可以沿用 IntelliJ 自带 Maven 和项目内缓存，或者从各工具的安装路径启动。
