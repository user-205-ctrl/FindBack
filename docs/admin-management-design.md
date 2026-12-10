# FindBack 管理员后台设计

## 功能与访问权限

| 页面 | 数据范围和操作 |
| --- | --- |
| 管理概览 | 显示实时待审核信息、待审认领、用户和实际归还总数。统计卡片可跳转，另外展示最近业务日志、归还和七天趋势 |
| 物品管理 | 查询各状态的启事，按关键词、类别、类型、状态及事件日期筛选，按发布时间分页排序 |
| 用户管理 | 按用户名、昵称或精确学号检索，可筛选角色与状态。仅允许停用、恢复普通学生 |
| 认领审核 | 沿用第六阶段的人工对照、竞争申请处理及解除交接锁定流程 |
| 操作日志 | 按类型、操作者用户名及时间筛选，分页、查看详情和导出筛选结果 |
| 数据统计与设置 | 查询指标、导出 CSV，查看环境并保存或恢复全局匹配阈值 |
| 个人中心 | 学生及管理员均可更新本人昵称、联系方式和密码 |

导航负责页面切换，`AdminService`、`StatisticsService`、`SettingsService` 自行调用 `AuthService.requireActive` 检查当前会话、管理员角色和数据库中的实时账号状态。学生账号停用后，登录和受保护业务都会重新检查账号状态。停用操作只改变状态列，发布、认领及归还历史留存。管理员账号不属于可被停用的范围，资料修改与密码更改都绑定当前账号。

```mermaid
flowchart LR
    A[管理员工作区] --> B[AdminService]
    A --> C[StatisticsService]
    A --> D[SettingsService]
    E[本人资料] --> F[ProfileService]
    B --> G[AuthService 校验当前启用会话]
    C --> G
    D --> G
    F --> G
    B --> H[ItemDao / UserDao / OperationLogDao]
    C --> I[StatisticsDao]
    D --> J[SQLiteSettingsDao]
    F --> H
    H --> K[(SQLite)]
    I --> K
    J --> K
```

## 关闭启事和日志

管理员可关闭待审核、已发布或已驳回的启事。详情展示照片、公开资料、发布者账号和昵称，以及按启事编号查询的历史审核操作。关闭时先填写原因，再由确认框核对动作。SQL 在事务中同时检查启事版本、原状态和待审核或已批准的认领。招领目标及关联寻物都受该检查保护。管理员可在认领审核中使用原有的合法解除锁定流程。已经归还的业务状态保留。

同一个写事务更新启事状态和版本，在 `item_closures` 保存关闭原因和操作者，写入审计日志和发布者消息。发布者可从消息打开本人详情查看关闭原因。关闭原因和认领凭据不会出现在操作日志或日志 CSV。日志投影识别已知操作，按记录提取对象编号，旧自由文本仅在属于规范化数字阈值摘要时显示。对第六阶段旧解除日志，投影只读认领编号，旧行本身保留。

## 个人中心和密码

`ProfileService` 返回可显示的本人资料。学生显示发布、申请和参与的实际归还，管理员显示本人审核次数。修改昵称和联系方式使用原有格式校验和专用的 SQL 更新。页面保存后刷新顶部与侧栏昵称。修改密码先验证原密码，再使用 `PasswordUtil` 生成新盐和 PBKDF2 凭据。写入带原哈希和盐条件，防止两个会话同时把密码覆盖成各自的新值。界面从输入框取出字符数组后清空字段，后台处理完成时清除数组。

## 阈值设置

`match_settings` 是 SQLite 单行配置，字段为 `normal` 与 `high`，允许 1–100，且高度匹配阈值须不低于普通阈值。无保存记录时读取 `MatchConfig` 的 60/85。恢复默认走同一写事务并记录配置变化。学生匹配查询和新发布触发的高度推荐通知都从各自事务读取当前配置。加权、同义词、类别差异、日期容差和资格过滤沿用第六阶段。临时放宽以 50 为上限，若普通阈值低于 51，则取比普通阈值低一分的值，最低 1 分。

## Java 课程知识点

| 知识点 | 实现 |
| --- | --- |
| 分层接口与权限 | `AdminService` 通过 `UserDao` 和 `ItemDao` 查找、更新记录，`AuthService` 绑定当前会话。[AdminService.java](../src/main/java/com/findback/service/AdminService.java) · [AuthService.java](../src/main/java/com/findback/service/AuthService.java) |
| JDBC 事务、参数绑定及并发 | `closeByAdministrator` 用版本和状态限制更新，写事务同时提交工单、日志和消息。[SQLiteItemDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteItemDao.java) |
| 继承、泛型、事件监听 | `AdminListPanel<T>` 统一表格和翻页，子类定义筛选和具体操作。[AdminListPanel.java](../src/main/java/com/findback/ui/AdminListPanel.java) |
| 字符数组、PBKDF2、异常处理 | `changePassword` 校验会话、原密码和写入条件，界面在后台任务结束时清除字符数组。[ProfileService.java](../src/main/java/com/findback/service/ProfileService.java) · [ProfilePanel.java](../src/main/java/com/findback/ui/ProfilePanel.java) |
| 文本 IO 与资源管理 | CSV 先写完整临时文件再移动到确认路径，并为公式前缀加文本保护。[CsvExport.java](../src/main/java/com/findback/util/CsvExport.java) |
