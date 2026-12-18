# FindBack 认证设计

## 启动及首次管理员设置

`Main` 在 Swing EDT 初始化 FlatLaf，再在 `SwingWorker` 中初始化 SQLite 和查询管理员状态。工作完成后，在 EDT 创建唯一的 `AuthWindow`。已有管理员的数据库显示登录页，其余数据库显示独立的首次设置页。启动失败时由主程序弹出错误提示并记录异常原因。

管理员由使用者在本机设置，用户名、昵称和密码来自当次填写。管理员密码最少 12 位。数据库中任何已有管理员都视为完成初始化，包括停用账号。服务层先检查当前状态，写入时再使用单条带条件的 `INSERT … SELECT … WHERE NOT EXISTS` 校验角色和登录标识。两个窗口即使同时通过前一次检查，SQLite 也只有一次首次写入能成功。已有用户表、约束和数据均可继续使用。

```mermaid
flowchart TD
    A["启动 FindBack"] --> B["EDT 安装 FlatLaf"]
    B --> C["后台初始化数据库并检查管理员"]
    C --> D{"已有管理员？"}
    D -- "是" --> L["显示登录页"]
    D -- "否" --> S["显示首次管理员设置页"]
    S --> H["校验表单并生成 PBKDF2 凭据"]
    H --> W["SQLite 条件写入首位管理员"]
    W -- "已创建或另一实例已创建" --> L
    W -- "校验或写入失败" --> S
```

## 注册

`AuthService.registerStudent` 只接收学生表单字段，并构造 `Student`。用户名采用 3–20 位 ASCII 字母、数字或下划线；学号采用 4–20 位数字字符串，保留前导零；昵称为 1–30 个字符。手机号或电子邮箱可留空。当次注册输入先做规范化和校验，密码字符本身保留原样。

`SQLiteUserDao` 在同一条写入语句中检查用户名及学号是否已出现在任一登录标识列内。这样可以防止其中一个用户的用户名与另一个用户的学号重叠。数据库唯一约束仍然生效，数据访问异常转换为可展示的提示并保留原始原因。用户名和学号沿用 SQLite 原有的按字面值比较规则。

```mermaid
flowchart TD
    A["填写学生注册表单"] --> B{"校验字段及两次密码"}
    B -- "失败" --> E["表单显示错误"]
    B -- "通过" --> H["生成盐和哈希，构造 Student"]
    H --> W{"SQLite 条件写入"}
    W -- "成功" --> L["返回登录并填入用户名"]
    W -- "标识冲突或存储失败" --> E
```

## 登录、权限与退出

`findByLoginIdentifier` 以同一查询匹配用户名和学号。遇到旧数据中的多行匹配，服务拒绝该登录标识，账号仍可尝试未冲突的另一标识。错误密码、未知账号、停用账号和不明确的旧标识使用同一条失败提示。

会话只保存用户编号、用户名、昵称和数据库中的角色。`UserSession` 的写入操作留在服务包内。登录的角色信息来自 DAO 还原的 `Student` 或 `Admin`。`requireAdministrator` 校验当前会话角色，再按编号重新读取账号，通过多态调用 `User.canReviewSubmissions()`，使已经停用的管理员也无法通过业务权限校验。

界面使用 `CardLayout` 切换页面。退出登录会清除会话、移除角色页并恢复登录页。账号数据访问、文件记忆操作和密码计算在后台运行，提交期间禁用表单操作，完成状态在 EDT 更新。

FindBack 是本地桌面应用。能够直接修改数据库文件的操作系统用户可以绕过应用权限控制，数据库文件的访问权限取决于本机操作系统。

```mermaid
flowchart TD
    A["输入用户名或学号及密码"] --> B["后台读取账号并验证密码"]
    B --> D{"唯一账号且启用，密码正确？"}
    D -- "否" --> E["显示账号或密码错误"]
    D -- "是" --> S["建立只含必要资料的会话"]
    S --> R{"数据库角色"}
    R -- "学生" --> U["学生验证页"]
    R -- "管理员" --> C["业务服务重新验证管理员权限"]
    C -- "通过" --> M["管理员验证页"]
    C -- "拒绝" --> E2["清除会话并显示提示"]
    U --> O["退出登录并移除角色页"]
    M --> O
    O --> A
```

## 密码与本地记忆

`PasswordUtil` 使用 JDK 标准库的 `SecureRandom`、600,000 次 PBKDF2-HMAC-SHA256 和 `MessageDigest.isEqual`。每次注册或管理员设置生成独立的 16 字节盐。数据库保存 Base64 编码的盐和 32 字节哈希。学生密码允许 8–128 位，管理员密码允许 12–128 位，均可包含特殊字符。

表单使用 `JPasswordField`。提交时读取 `char[]`、清空输入框并在后台任务的 `finally` 中清理数组。登录成功后，`RememberedAccountStore` 只按用户选择保存或删除登录标识。文件与数据库放在同一目录，使用独立文件名并加入 Git 忽略规则。`UserSession` 只保留登录后的显示及权限数据。

登录前会拒绝超过 128 个码点的输入，避免把无界密码数组交给 PBKDF2。账号不存在时会用固定的虚拟凭据执行一次同等代价的 PBKDF2；停用账号也先完成凭据校验后统一报“账号或密码错误。”，不因分支短路提前返回。此措施用于降低登录标识枚举的时序差异，不等同于网络服务的速率限制；单机桌面版仍未设置失败次数锁定，防暴力破解依赖本机账户与文件系统权限。

## 类与方法

| 类 | 负责的方法或行为 |
| --- | --- |
| `Main` | 安装主题、后台建库、读取初始化状态、处理启动失败 |
| `AuthWindow` | 绑定事件、调度后台任务、切换页面、退出并移除角色页 |
| `AuthForms` / `BrandPanel` | 表单布局和状态提示 / Java2D 品牌展示 |
| `AuthService` | `registerStudent`、`login`、`logout`、`initializeAdministrator`、`requireAdministrator` |
| `UserSession` | 持有经过认证的 `Account`，提供只读的当前会话 |
| `UserDao` / `SQLiteUserDao` | 登录标识查找、管理员存在检查及条件插入 |
| `PasswordUtil` / `RememberedAccountStore` | 确认密码凭据 / 保存或清除本地登录标识 |
| `AuthException` | 传递用户可读提示并保留底层异常 |

```mermaid
classDiagram
    class Main
    class AuthWindow
    class AuthForms
    class AuthService
    class UserSession
    class Account
    class UserDao {
        <<interface>>
    }
    class SQLiteUserDao
    class User {
        <<abstract>>
    }
    class Student
    class Admin
    class PasswordUtil
    class RememberedAccountStore
    Main --> AuthWindow
    AuthWindow --> AuthForms
    AuthWindow --> AuthService
    AuthWindow --> RememberedAccountStore
    AuthService --> UserDao
    AuthService --> PasswordUtil
    AuthService *-- UserSession
    UserSession o-- Account
    UserDao <|.. SQLiteUserDao
    SQLiteUserDao ..> User
    User <|-- Student
    User <|-- Admin
```

## Java 课程知识点

- `User` 封装资料，`Student`、`Admin` 重写角色方法。认证和审核权限通过父类引用取得真实行为。[AuthService.java](../src/main/java/com/findback/service/AuthService.java)
- 业务层依赖 `UserDao` 接口，SQLite 实现使用 `PreparedStatement` 和 try-with-resources。[SQLiteUserDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteUserDao.java)
- `Account` 记录类封装会话快照，`AuthException` 跨层传递提示和异常链。[UserSession.java](../src/main/java/com/findback/service/UserSession.java) · [AuthException.java](../src/main/java/com/findback/exception/AuthException.java)
- Swing 事件监听器、默认按钮和 `CardLayout` 实现交互。泛型 `SwingWorker` 在后台计算，并将完成结果交回 EDT。[AuthWindow.java](../src/main/java/com/findback/ui/AuthWindow.java)
- Java2D 路径、曲线和图标接口实现品牌标记。JUnit 使用临时 SQLite 文件验证权限和并发初始化行为。[BrandPanel.java](../src/main/java/com/findback/ui/BrandPanel.java) · [AuthServiceTest.java](../src/test/java/com/findback/service/AuthServiceTest.java)
