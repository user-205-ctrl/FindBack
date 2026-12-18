# FindBack

**校园智能失物招领系统 · Find what matters.**

FindBack 是杭州师范大学计算机专业 Java 程序设计课程第 7 组的期末项目。它是一款面向校园失物招领的桌面应用，希望让遗失有迹可循，让归还有处可寻。

## 功能概览

| 使用者 | 主要功能 |
| --- | --- |
| 学生 | 注册登录、发布寻物或招领启事、上传物品图、组合搜索、查看匹配推荐、申请认领、确认交接、查看站内消息及维护个人资料。 |
| 管理员 | 审核启事和认领、管理启事与学生账号、查看统计和操作日志、导出 CSV 及调整匹配阈值。 |

智能匹配在本地完成。管理员核对申请凭据，实际交接后由认领双方确认。更多流程见 [认领设计](docs/claim-workflow.md) 和 [匹配算法](docs/matching-algorithm.md)。

## 技术栈

| 技术 | 用途 |
| --- | --- |
| Java 17 | 编译目标和最低运行版本 |
| Maven | 依赖管理、构建和启动 |
| Swing | JDK 自带的桌面界面组件 |
| FlatLaf 3.6 | Swing 浅色主题和统一组件外观 |
| SQLite JDBC 3.50.3.0 | 本地 SQLite 数据持久化的运行时驱动 |
| JUnit Jupiter 5.13.4 | 认证、导航、发布搜索、匹配、认领状态、事务及消息的自动化测试 |
| Git | 版本管理 |

Maven 使用 Resources 插件处理 UTF-8 资源并注入应用版本，Compiler 插件编译 Java 17 字节码，Surefire 插件运行 JUnit 5 测试，Exec 插件从项目依赖类路径启动 Swing。

## 系统架构

```mermaid
flowchart LR
    UI["Swing 界面 · ui"] --> Service["认证和业务逻辑 · service"]
    Service --> DAO["JDBC 查询与写入 · dao"]
    DAO --> DB[("SQLite")]
    Service --> Files["本地图片与 CSV 文件"]
```

`Main` 初始化数据库并打开登录窗口。`model` 保存实体、角色和状态等领域类型。`service` 在办理业务前校验登录会话和角色，在审核、归还等流程中协调数据库事务。界面使用 `SwingWorker` 执行数据库查询等耗时任务。表结构与状态流转分别见 [数据库设计](docs/database-design.md) 和 [认领设计](docs/claim-workflow.md)。

## 构建与运行

**直接运行**。在 Windows 解压发布 ZIP，保留 `lib/`，安装 Java 17 或兼容的较新 JDK 后双击 `run.bat`。启动脚本以所在目录为工作目录，适用于中文和空格路径。发布目录也可执行 `java -jar FindBack.jar`。[发布、安装与隔离演示](docs/release-guide.md)

**从源码构建**。使用 JDK 17+ 和 Maven 3.9+。终端可使用 `mvn`，也可由 IntelliJ IDEA 内置 Maven 运行。首次构建需要下载依赖。

```powershell
mvn clean verify
mvn compile exec:java
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\package-release.ps1
```

`clean verify` 编译、执行测试并生成 `target/findback-1.0-SNAPSHOT.jar` 及 `target/lib/`。打包脚本生成 `target/FindBack-1.0-SNAPSHOT-windows.zip`。`compile exec:java` 直接从开发环境启动 Swing。带完整本地缓存时可附加 `-o "-Dmaven.repo.local=.maven-cache"`。

## 自动化测试

```powershell
mvn "-Djava.awt.headless=true" test
```

测试覆盖登录与角色权限、数据库迁移、匹配、认领和归还事务、统计及 CSV 导出。测试使用独立的临时 SQLite 库及图片目录。Maven 在 `target/surefire-reports/` 写出本机报告。期末审计复验中，150 项测试全部通过，失败、错误及跳过均为 0；原第八阶段的 143 项基线及复验环境见 [最终测试报告](docs/final-test-report.md)。本轮审计记录见 [审计日志](audit/AUDIT_LOG.md)。

## 首次设置与登录

1. 首次启动时，如果当前数据库还没有管理员，窗口会打开「首次设置管理员」。请自行设置用户名、昵称及 12–128 位密码。创建成功后，用该管理员用户名登录。
2. 学生点击登录页的「立即注册」，填写用户名、学号、昵称及密码。联系方式可留空。提交成功后回到登录页并自动填入用户名。
3. 学生可使用用户名或学号登录。勾选「记住账号」后只在本地保存当前用户名或学号。取消勾选并完成一次登录会清除已保存的账号。
4. 学生和管理员分别进入各自的主界面。点击侧栏「退出登录」可清除会话并返回登录页。再次启动程序后，已注册的账号仍可登录。

用户名允许 3–20 位字母、数字或下划线。学号允许 4–20 位数字并保留前导零。学生密码为 8–128 位，支持特殊字符。联系信息可填写电话或电子邮箱。

`run.bat --demo` 提供隔离演示入口。首次在 `data/demo/` 创建带有「【演示】」标记的两条公开启事。正常启动仍使用独立的正式库。两个环境的管理员均由首次使用者自行创建。

首次管理员设置仅适用于尚无管理员的数据库。已有管理员即关闭该入口，停用管理员也不会重开入口。FindBack 是本地桌面应用；能够直接修改 SQLite 文件的操作系统用户可以绕过应用权限控制。认证流程、权限边界及类图见 [认证设计](docs/authentication-design.md)。

## 系统主界面

学生端首页显示待找回、待认领、已找回及最近六条公开启事。管理员首页显示待审核信息、待处理认领、累计用户和已完成归还。统计来自当前 SQLite 数据库，首页可用顶部「刷新」重新查询。

侧栏和首页的发布按钮可打开寻物或招领表单。失物大厅支持组合筛选、结果总数及详情查看。学生可打开智能匹配、我的发布、我的认领及消息中心。管理员从「信息审核」和「认领审核」完成两类审核。顶部消息中心显示当前登录用户的未读数。

窗口支持调整尺寸，内容区可纵向滚动。主界面设计、统计口径及组件用法见 [主界面设计](docs/ui-design.md)，构建和桌面验证见 [第四阶段验收](docs/stage-04-review.md)。

## 发布到查找

1. 学生选择「发布寻物」或「发布招领」，填写启事和隐藏特征，可选上传一张 JPG、JPEG 或 PNG 图片，单张最大 5 MB。提交后可在「我的发布」确认状态为「待审核」。
2. 管理员从「信息审核」打开待审核启事。可以通过审核或填写原因后驳回。审批结果、消息和操作日志在同一事务中保存。
3. 另一位学生在失物大厅按类型、关键词、类别、地点或日期筛选，使用上一页和下一页浏览结果，并打开详情。公开详情展示昵称及公开物品字段。
4. 发布者可查看驳回原因、修改后重新送审或确认关闭启事。返回首页或点击「刷新」可重新读取统计和列表。

默认库的图片存放在 `data/images/`，SQLite 保存相对路径。另选数据库时，图片目录随数据库的位置隔离。应用验证图片实际格式和像素尺寸，并保存处理后的副本。图片缺失或损坏时显示分类图标。[物品管理设计](docs/item-management-design.md)

## 匹配到归还

1. 在「智能匹配」选择本人已发布的启事，点击「开始匹配」。匹配完全在本地计算，默认展示通过相关性检查且综合分达到 60 的前 20 条。可查看推荐原因和明细。无结果时可临时放宽。管理员可在系统设置调整普通及高度匹配阈值。[匹配算法与计算实例](docs/matching-algorithm.md)
2. 失主从符合条件的招领详情提交认领，填写认领理由及物品独有特征，也可关联本人已公开的寻物启事。招领发布时填写的隐藏特征只供发布者和审核人员使用。
3. 管理员打开「认领审核」，对照证明与隐藏特征、查看关联寻物并写下审核意见。审核通过后锁定招领启事并驳回竞争中的其他待审核申请。遇到交接失败，可记录原因后解除锁定。
4. 实际交接后，申请人在「我的认领」确认已收到，发布者在「我的发布」确认已交付。两边确认后，系统将招领和符合条件的关联寻物标为已找回。
5. 「消息中心」接收信息审核、高度匹配、认领审核及归还进度通知。支持查看相关记录、仅看未读及单条或全部标记已读。发布者收到的认领/归还进度通知不携带认领编号，点击「前往我的发布」查看并完成「确认已交付」；申请人和管理员仍从「查看认领记录」进入对应记录。[认领权限、状态与事务](docs/claim-workflow.md)

## 管理员后台与个人中心

- 管理概览提供审核快捷入口、近七天趋势、最近业务操作及成功归还。物品管理可筛选启事、查看审核历史，并填写原因关闭违规或无效启事。
- 用户管理可查询账号和业务数量，停用或恢复学生。个人中心支持修改本人昵称、联系方式及密码。
- 数据统计按近七天、近三十天、全部时间或自定义日期显示指标和图表。自定义日期区间最长 3660 天（约 10 年），避免极端跨度在汇总、绘图或导出时扩张出数百万个日统计项；「全部时间」按实际数据范围聚合。数据统计与操作日志均支持 UTF-8 CSV 导出。
- 系统设置展示运行环境和存储位置。全局阈值保存到 SQLite，恢复默认可回到第六阶段的 60/85。

[管理员后台设计](docs/admin-management-design.md) · [统计口径与图表](docs/statistics-design.md) · [第七阶段验收](docs/stage-07-review.md)

## 数据库

从项目根目录启动时，应用会在显示窗口前初始化 `data/findback.db`。每个 SQLite 连接都启用外键。初始化可重复执行，已有记录会保留。若要将当次运行的数据放在独立文件，可指定路径。

```powershell
mvn "-Dfindback.db.path=target/demo-findback.db" compile exec:java
```

`users` 管理账号，`items` 保存寻物和招领启事，`claims` 保存认领申请及审核记录，`notifications` 保存用户通知，`operation_logs` 保存操作日志。初始化脚本可在 [schema.sql](src/main/resources/schema.sql) 查看，字段、外键、状态和 Mermaid 图见 [数据库设计](docs/database-design.md)。

记住的账号存放在对应数据库旁的 `.findback-account` 文件中。例如默认库使用 `data/findback.db.findback-account`，文件内容只有登录标识。数据库和账号记忆文件都由 Git 忽略。

| 类或包 | 作用 |
| --- | --- |
| `AppConfig`、`DatabaseUtil` | 解析数据库路径，创建 SQLite 连接及执行共享事务 |
| `DatabaseInitializer` | 在事务中运行建表脚本 |
| `model` | 核心实体、枚举及公开物品展示数据 |
| `dao`、`dao.sqlite` | DAO 接口、SQLite 实现和查询结果映射 |
| `AuthService`、`UserSession` | 认证与权限验证，以及应用内会话 |
| `AuthWindow`、`AuthForms` | 在单个顶层窗口内切换初始化、登录、注册和登录后的主界面 |
| `MainWindow`、`NavigationManager` | 角色侧栏、顶部工具栏和 CardLayout 页面切换 |
| `DashboardService`、`SQLiteDashboardDao` | 权限校验、首页指标和最新公开启事查询 |
| `ItemService`、`SQLiteItemDao` | 发布、编辑、关闭、审核、搜索和详情 |
| `MatchService`、`WeightedMatchStrategy` | 查询公开候选、计算加权分数并排序 |
| `ClaimService`、`SQLiteClaimDao` | 提交、审核、交接确认与解除锁定 |
| `NotificationService`、`SQLiteNotificationDao` | 站内消息、未读数量及匹配通知去重 |
| `ImageStorageService` | 校验图片内容、生成预览及保存本地副本 |
| `PasswordUtil` | 使用随机盐和 PBKDF2 生成及验证密码凭据 |
| `RememberedAccountStore` | 保存或清除本地登录标识 |
| `DataAccessException` | 提供出错操作的上下文并保留原始异常链 |

启动时将旧库增量迁移至版本 2，保留原有数据，为认领记录补充两方确认时间，为消息补充相关记录链接及匹配去重键。Maven 测试在 `target/` 下使用独立数据库及图片目录。[第五阶段验收](docs/stage-05-review.md) · [第六阶段验收](docs/stage-06-review.md)

第七阶段启动时创建 `item_closures` 和 `match_settings`，分别保存管理员关闭原因和全局匹配阈值。已有数据库可直接由新版应用初始化。

## 交付边界与开发记录

- 系统面向本地桌面使用。站内消息和后台业务使用同一个 SQLite 库。能直接读写该文件的操作系统账号应由部署方控制。
- 发布草稿保存在本次登录会话内。日期筛选支持手动录入 ISO 日期，实际线下交付仍由认领双方确认。
- 历史归还缺少确认时间且无完成日志时，只计入全部时间的归还总数。
- 开发过程中使用了 AI 协助阅读项目、实现及精修代码、调试、运行测试与整理文档。小组的操作验证与实际贡献以真实记录为准。

[最终界面设计](docs/final-ui-design.md) · [第八阶段验收](docs/stage-08-review.md) · [课程知识点与源码](docs/course-knowledge-map.md)

## 项目目录

```text
FindBack/
├── .gitignore
├── AGENTS.md
├── README.md
├── run.bat
├── scripts/package-release.ps1
├── docs/
│   ├── authentication-design.md
│   ├── admin-management-design.md
│   ├── database-design.md
│   ├── item-management-design.md
│   ├── matching-algorithm.md
│   ├── claim-workflow.md
│   ├── stage-02-review.md
│   ├── stage-03-review.md
│   ├── stage-04-review.md
│   ├── stage-05-review.md
│   ├── stage-06-review.md
│   ├── stage-07-review.md
│   ├── stage-08-review.md
│   ├── final-ui-design.md
│   ├── final-test-report.md
│   ├── release-guide.md
│   ├── course-knowledge-map.md
│   ├── statistics-design.md
│   └── ui-design.md
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/findback/
    │   │   ├── Main.java
    │   │   ├── config/AppConfig.java
    │   │   ├── dao/                 DAO 接口和 sqlite 实现
    │   │   ├── exception/           数据访问及认证异常
    │   │   ├── model/               核心实体、枚举及查询模型
    │   │   ├── service/             认证、概览、物品及图片业务
    │   │   ├── ui/
    │   │   │   ├── AuthForms.java
    │   │   │   ├── AuthWindow.java
    │   │   │   ├── BrandPanel.java
    │   │   │   ├── MainWindow.java
    │   │   │   ├── NavigationManager.java
    │   │   │   ├── DashboardPanel.java
    │   │   │   ├── AdminDashboardPanel.java
    │   │   │   ├── …                其他共用组件
    │   │   │   ├── StartupWindow.java
    │   │   │   └── ThemeManager.java
    │   │   └── util/                SQLite 与密码工具
    │   └── resources/
    │       ├── findback.properties
    │       ├── schema.sql
    │       ├── icons/.gitkeep
    │       └── images/.gitkeep
    └── test/java/com/findback/
        ├── config/AppConfigTest.java
        ├── dao/sqlite/SQLitePersistenceTest.java
        ├── service/AuthServiceTest.java
        ├── service/DashboardServiceTest.java
        ├── ui/                      主题、导航及异步页测试
        └── util/
            ├── PasswordUtilTest.java
            └── RememberedAccountStoreTest.java
```
