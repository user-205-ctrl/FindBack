# FindBack 第三阶段开发与验收记录

日期为 2026 年 12 月 3 日，以下执行时间为北京时间。

第三阶段已完成，等待小组人工验收。当前启动入口提供首次管理员设置、学生注册、用户名或学号登录、角色验证页面、退出登录及本地账号记忆。第四阶段的业务主界面仍为后续工作。

## 本次文件变更

| 范围 | 新增 |
| --- | --- |
| `src/main/java/com/findback/exception` | `AuthException.java` |
| `src/main/java/com/findback/service` | `AuthService.java`、`UserSession.java` |
| `src/main/java/com/findback/ui` | `AuthForms.java`、`AuthWindow.java`、`BrandPanel.java` |
| `src/main/java/com/findback/util` | `RememberedAccountStore.java` |
| `src/test/java/com/findback` | `service/AuthServiceTest.java`、`util/RememberedAccountStoreTest.java` |
| `docs` | `authentication-design.md`、`stage-03-review.md` |

修改了 `.gitignore`、`pom.xml`、`README.md`、`Main.java`、`UserDao.java`、`SQLiteUserDao.java`、`ThemeManager.java`。认证使用现有的表、实体及 PBKDF2 工具。Maven 仍以 Java 17 为编译目标，使用原有依赖版本。开发前后正式库 `data/findback.db` 的 SHA-256 哈希一致，运行验证使用项目 `target/` 下的独立数据库。

## 实现与课程知识点

| 知识点 | 对应实现 |
| --- | --- |
| 封装、记录类 | 会话仅保留编号、用户名、昵称和角色。账号记忆文件仅保留登录标识。[UserSession.java](../src/main/java/com/findback/service/UserSession.java#L8) · [RememberedAccountStore.java](../src/main/java/com/findback/util/RememberedAccountStore.java#L11) |
| 抽象类、继承、重写和多态 | 注册构造 `Student`，首次设置构造 `Admin`。登录时由数据库记录还原实际子类，管理员服务通过 `User.canReviewSubmissions()` 验证权限。[AuthService.java](../src/main/java/com/findback/service/AuthService.java#L126) |
| 接口、JDBC、异常处理 | 认证依赖 `UserDao`。SQLite 使用参数绑定，一条条件插入同时检查跨列标识冲突及首次管理员条件。业务异常提供用户提示并保留原始数据库异常。[SQLiteUserDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteUserDao.java#L63) · [AuthException.java](../src/main/java/com/findback/exception/AuthException.java) |
| 事件监听和后台线程 | 一个窗口通过 `CardLayout` 切换页面。`SwingWorker` 执行数据库及密码操作，EDT 更新页面，提交期间禁用表单控件。[Main.java](../src/main/java/com/findback/Main.java#L31) · [AuthWindow.java](../src/main/java/com/findback/ui/AuthWindow.java#L237) |
| Java2D 和界面组件 | 品牌区绘制定位标记、放大镜及地图线条；表单使用 FlatLaf、焦点样式和布局管理器。[BrandPanel.java](../src/main/java/com/findback/ui/BrandPanel.java#L26) · [AuthForms.java](../src/main/java/com/findback/ui/AuthForms.java) |

密码存储、注册与登录流程、权限边界及 Mermaid 流程图与类图见 [认证设计](authentication-design.md)。

## Maven 和 JUnit 实测

使用 JDK 21.0.7、IntelliJ 自带 Maven 3.9.16 和项目内 `.maven-cache/` 离线执行 `verify`。第三阶段重编译了 **49 个主源码文件和 6 个测试源码文件**，编译参数为 `release 17`。最终一次 Maven 校验于 **15:07:31** 完成，控制台显示 **BUILD SUCCESS**。

| 测试类 | 总数 | 通过 | 失败 | 错误 | 跳过 |
| --- | ---: | ---: | ---: | ---: | ---: |
| AppConfigTest | 2 | 2 | 0 | 0 | 0 |
| SQLitePersistenceTest | 13 | 13 | 0 | 0 | 0 |
| AuthServiceTest | 24 | 24 | 0 | 0 | 0 |
| ThemeManagerTest | 1 | 1 | 0 | 0 | 0 |
| PasswordUtilTest | 3 | 3 | 0 | 0 | 0 |
| RememberedAccountStoreTest | 2 | 2 | 0 | 0 | 0 |
| **合计** | **45** | **45** | **0** | **0** | **0** |

新增用例覆盖注册资料校验、重复用户名与学号、用户名及学号跨列冲突、SQLite 唯一约束异常、两种登录标识、错误密码、未知及停用账号、首次及并发管理员初始化、角色验证、学生越权拒绝、退出清除会话、重新打开数据库后登录，以及账号记忆的持久化和清除。

## Windows 桌面实测

- 通过实际显示的窗口完成管理员首次设置、管理员登录及退出、学生注册、学号登录及退出。验证了密码显示切换、注册后自动填入用户名、两次密码不一致提示、登录失败提示和重复提交禁用。
- 在 `820 × 540` 的最小窗口下核对了注册字段、提示及提交按钮；另启 Java 进程，以 125% 缩放打开同一临时数据库，确认直接进入登录页、恢复记住的学号，能够重新登录并清除记忆。组件级自动操作验证了登录的默认按钮和账号到密码的焦点顺序。
- 将临时数据库路径指向目录，确认启动失败时显示数据库错误对话框，应用日志保留 SQLite 原因。最终实测 `compile exec:java` 可正常打开认证窗口，关闭后约 1.6 秒退出，进程返回 `0`。

## 实际问题与处理

| 问题 | 处理及结果 |
| --- | --- |
| 最小尺寸下，注册页较长的用户名输入提示出现省略 | 缩短提示并调整表单留白；最终截图和组件检查确认输入提示和操作按钮完整可见 |
| 从 Maven 启动后，窗口关闭时 Exec 插件等待 SwingWorker 的守护线程约 15 秒并发出警告 | 在原有 Exec 插件配置中关闭对守护线程的等待回收。复测时等候约 1.6 秒，进程返回 `0`，原警告消失 |

## 人工验收与下一阶段

建议小组成员用自己的 Windows 显示设置复核键盘连续操作、高 DPI 和多屏切换，并在实际使用的数据库上由负责人完成首次管理员设置。当前权限控制针对应用内操作，拥有 SQLite 文件写权限的操作系统用户可以绕过它。

第四阶段可沿用当前会话、角色验证和单窗口导航，接入学生端与管理员端主界面。接入涉及管理权限的业务操作时，仍应在服务入口校验角色；公开物品页面可使用现有 `ItemSummary`。
