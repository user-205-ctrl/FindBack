# FindBack 主界面设计

## 窗口与布局

`AuthWindow` 是应用的顶层 JFrame。首次设置、登录和注册仍使用原来的双栏界面。认证成功后，窗口挂载当前角色专用的 `MainWindow` 内容面板。默认主界面尺寸为 1280 × 800，最小尺寸为 1000 × 650，可用桌面较小时按实际边界限制。退出后会恢复登录窗口原有尺寸和位置。

主界面用 `BorderLayout` 划分左侧固定宽度的 `SidebarPanel` 与右侧工作区。工作区上方是 `HeaderPanel`，中间是页面容器。主页和占位页的内容区使用纵向滚动，最新物品列表根据可用宽度排为 1–3 列。

```mermaid
flowchart LR
    A["AuthWindow 认证页"] -->|"登录成功"| B["MainWindow 工作区"]
    B --> S["SidebarPanel / HeaderPanel"]
    S --> N["NavigationManager"]
    N --> C["CardLayout 主页和业务入口"]
    C --> W["SwingWorker"]
    W --> D["DashboardService"]
    D --> Q["SQLiteDashboardDao / SQLiteItemDao"]
    B -->|"清会话并回收工作区"| A
```

## 角色导航

| 角色或分组 | 菜单 |
| --- | --- |
| 学生工作台 | 首页概览、失物大厅、发布寻物、发布招领、智能匹配 |
| 学生个人空间 | 我的发布、我的认领、消息中心、个人中心 |
| 管理工作台 | 管理概览、信息审核、认领审核、物品管理、用户管理、数据统计、操作日志、系统设置、个人中心 |

顶部显示当前页标题、消息入口和用户入口。点击消息图标打开消息中心占位页，点击顶部昵称打开个人中心，主页上的刷新按钮重新读取数据库。管理员的消息入口位于顶部工具栏。侧栏底部显示当前用户的头像占位图标、昵称、角色及退出入口。

`NavigationManager` 根据角色建立可打开页面的集合。通过 `install(Page, JComponent)` 登记合法页面，随后用 `open(Page)` 切换卡片。切换成功后统一回调更新工具栏和侧栏选中状态。管理员从顶部进入消息页时，侧栏清除原来的选中项。受限角色尝试打开另一角色页面时，当前页面和选中态保持原样。

## 数据口径与异步查询

| 指标 | SQLite 口径 |
| --- | --- |
| 待找回 | 类型为 `LOST`，状态为 `PUBLISHED` 或 `CLAIM_VERIFYING` |
| 待认领 | 类型为 `FOUND`，状态为 `PUBLISHED`，且无 `RETURNED` 申请 |
| 已找回 / 已完成归还 | 非待审核、非驳回的 `FOUND` 物品，且存在 `RETURNED` 申请。用 `EXISTS` 按物品计数，已归还后关闭的物品仍计入历史 |
| 待审核信息 | 状态为 `PENDING_REVIEW` 的物品 |
| 待处理认领 | 状态为 `PENDING_REVIEW` 的认领申请 |
| 累计用户 | `users` 表中的全部账号 |

学生首页在同一个 SQLite 读取事务内获得统计和最新六项。最新列表沿用现有公开状态 `PUBLISHED`、`CLAIM_VERIFYING`、`RECOVERED`，按发布时间及编号倒序排列。查询只读取 `ItemSummary` 对应的字段。空库计数为 0，列表显示空状态。

`DashboardPage` 用 `SwingWorker` 在后台读取 SQLite 和生成本地图片缩略图。加载、失败及重试状态在 EDT 显示。刷新、换页或退出时，先解除旧任务与页面的关联，再取消任务。完成回调核对任务身份和页面状态后才允许渲染。`DashboardService` 在查询前后核对会话快照，管理概览还调用认证服务检查数据库中的管理员角色和账号状态。

## 公共组件的用法

| 组件 | 用法 |
| --- | --- |
| `SidebarPanel` / `HeaderPanel` | 传入当前账号和导航回调。侧栏用 `select(Page)` 同步选中态，工具栏用 `display(Page, boolean)` 同步标题和刷新入口 |
| `StatCard` | 传入指标名称、实际计数、短说明、图标及配色，按角色在首页组合 |
| `ItemCard` | 传入 `ItemSummary` 及可空的本地缩略图。空图显示物品类别线性图标 |
| `EmptyStatePanel` | 传入图标、标题、说明和可用按钮，适用于加载、空数据和失败重试 |
| `PlaceholderPanel` | 传入 `Page`，显示路由名称、功能范围和待开放提示 |
| `IconFactory` | `brand(size)` 复用认证品牌图标，`line(symbol, size, color)` 绘制统一线性图标 |
| `DashboardPanel` / `AdminDashboardPanel` | 传入当前会话与 `DashboardService`，由工作区启动、刷新和停用页面 |

`ThemeManager` 统一品牌色 `#0D9488`、侧栏 `#142638`、选中背景 `#234B56`、页面背景 `#F3F6FA`、卡片 `#FFFFFF`、正文 `#162B3D`、次要文字 `#64748B` 与边框 `#DBE2EA`。页面常用外边距为 24 像素，卡片圆角半径约 12 像素。导航背景过渡约 160 毫秒，页面淡入约 170 毫秒，卡片使用轻量悬停边框反馈。退出时停止计时器。

Java2D 使用统一逻辑坐标绘制定位品牌图标、线性功能图标和横幅装饰，随 Swing 缩放。图片仅从项目目录内的实际本地文件读取，会校验真实路径并抽样生成缩略图。远程、缺失或不可读的路径使用分类图标。数据库昵称、物品名称和地点按纯文本显示。

## Java 课程知识点

- **组合与布局管理器**：工作区组合侧栏、工具栏与卡片页面，滚动区和物品网格按可用空间布局。[MainWindow.java](../src/main/java/com/findback/ui/MainWindow.java) · [DashboardPanel.java](../src/main/java/com/findback/ui/DashboardPanel.java)
- **接口、记录类和 JDBC**：概览接口与 SQLite 实现分离，记录类保存查询结果，读事务保证同一首页的统计与列表一致。[DashboardDao.java](../src/main/java/com/findback/dao/DashboardDao.java) · [SQLiteDashboardDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteDashboardDao.java)
- **枚举、CardLayout 和事件监听**：路由枚举提供名称和图标，页面事件统一驱动选中态。[NavigationManager.java](../src/main/java/com/findback/ui/NavigationManager.java) · [SidebarPanel.java](../src/main/java/com/findback/ui/SidebarPanel.java)
- **泛型、SwingWorker 和会话校验**：两个首页复用异步生命周期。服务层校验角色和当前会话。[DashboardPage.java](../src/main/java/com/findback/ui/DashboardPage.java) · [DashboardService.java](../src/main/java/com/findback/service/DashboardService.java)
- **Java2D 与 Swing Timer**：用路径和图形原语绘制图标，从短生命周期定时器获取颜色和透明度插值。[IconFactory.java](../src/main/java/com/findback/ui/IconFactory.java) · [NavigationManager.java](../src/main/java/com/findback/ui/NavigationManager.java)
