# FindBack 第四阶段开发与验收记录

日期为 2026 年 12 月 3 日，以下执行时间为北京时间。

第四阶段已完成，等待人工验收。学生端和管理员端使用同一个顶层窗口，各自具有导航菜单和由 SQLite 驱动的首页。其余业务入口使用统一的待开放说明页。

## 前置验收

- 核对了第一、第二阶段合并验收报告和第三阶段报告。上一阶段 Surefire 记录为 45 项通过，退出等待问题已在第三阶段解决，最终 Maven 启动日志无守护线程退出警告。
- 核对了原有 `AuthWindow`、`AuthService` 和 `UserSession`。第四阶段继续用已有会话决定角色，只在登录成功后挂载工作区，注销后恢复已有的认证页面。
- 本次用实际窗口走了首次设置管理员、学生注册、登录与退出流程。认证界面保留原有布局，品牌图标的绘制代码由认证页和侧栏共用。将同尺寸的第三、第四阶段登录截图对比，左侧起始 44% 区域像素一致。

## 新增与修改的文件

| 范围 | 新增 |
| --- | --- |
| `src/main/java/com/findback/model` | `DashboardData.java` |
| `src/main/java/com/findback/dao` | `DashboardDao.java`、`sqlite/SQLiteDashboardDao.java` |
| `src/main/java/com/findback/service` | `DashboardService.java` |
| `src/main/java/com/findback/ui` | `MainWindow.java`、`NavigationManager.java`、`SidebarPanel.java`、`HeaderPanel.java`、`StatCard.java`、`ItemCard.java`、`EmptyStatePanel.java`、`PlaceholderPanel.java`、`IconFactory.java`、`UiLayout.java`、`ThumbnailLoader.java`、`DashboardPage.java`、`DashboardPanel.java`、`AdminDashboardPanel.java` |
| `src/test/java/com/findback` | `service/DashboardServiceTest.java`、`ui/NavigationManagerTest.java`、`ui/DashboardPageTest.java` |
| `docs` | `ui-design.md`、`stage-04-review.md` |

修改 `README.md`、`Main.java`、`SQLiteItemDao.java`、`AuthWindow.java`、`AuthForms.java`、`BrandPanel.java` 和 `ThemeManager.java`。正式库 `data/findback.db` 在开发前后的 SHA-256 一致，桌面验证写入项目 `target/` 下的单独数据库。

## 架构、统计和课程知识点

| 功能 | 实现及源码 |
| --- | --- |
| 工作区组合 | 登录成功后使用已有 JFrame 挂载左侧导航、顶部工具栏和右侧页面容器。[MainWindow.java](../src/main/java/com/findback/ui/MainWindow.java#L21) · [AuthWindow.java](../src/main/java/com/findback/ui/AuthWindow.java#L224) |
| 枚举、事件监听和 CardLayout | 路由枚举保存标题及图标。选中态、顶部标题和页面卡片由同一切换回调更新。[NavigationManager.java](../src/main/java/com/findback/ui/NavigationManager.java#L115) |
| 接口及 JDBC | 学生统计读取公开待找回、开放认领和已完成归还的数量。归还使用 `EXISTS` 按物品去重，最新六项沿用公开字段和公开状态。管理员统计读取待审核信息、待处理认领、累计用户和归还数。[SQLiteDashboardDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteDashboardDao.java#L29) · [SQLiteItemDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteItemDao.java#L186) |
| 泛型、线程和会话隔离 | `DashboardPage<T>` 共用 `SwingWorker` 及错误重试。服务层对真实会话和管理员资格校验，注销或换页后后台回调无法更新已失效页面。[DashboardPage.java](../src/main/java/com/findback/ui/DashboardPage.java#L44) · [DashboardService.java](../src/main/java/com/findback/service/DashboardService.java#L27) |
| Java2D 和 Swing Timer | 统一线性图标和品牌图标，导航背景过渡和卡片切换使用短时 Timer。[IconFactory.java](../src/main/java/com/findback/ui/IconFactory.java) · [SidebarPanel.java](../src/main/java/com/findback/ui/SidebarPanel.java) |

路由清单、统计状态范围、组件用法和异步机制详见 [主界面设计](ui-design.md)。

## Maven 和 JUnit 实测

使用 JDK 21.0.7、IDEA 内置 Maven 3.9.16 和项目缓存离线执行 `verify`。最终构建于 **15:52:05** 完成，编译了 **67 个主源码文件和 9 个测试源码文件**，目标为 **Java 17**，返回 **BUILD SUCCESS**。另实测原启动命令 `compile exec:java` 能正常打开窗口，关闭后返回 `0`。

| 测试范围 | 总数 | 通过 | 失败 | 错误 | 跳过 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 前三阶段已有用例 | 45 | 45 | 0 | 0 | 0 |
| DashboardServiceTest | 8 | 8 | 0 | 0 | 0 |
| NavigationManagerTest | 3 | 3 | 0 | 0 | 0 |
| DashboardPageTest | 2 | 2 | 0 | 0 | 0 |
| **总计** | **58** | **58** | **0** | **0** | **0** |

新增测试验证空库、去重和统计口径、公开记录排序与过滤、敏感字段隔离、学生越权拒绝、停用管理员拒绝、跨会话隔离、角色菜单和选中状态，以及快速刷新替换旧任务和读取失败后的重试。数据库用例使用独立临时库。

## Windows 桌面实测

- 在 JDK 21 与桌面实际 150% 缩放下完成首次设置、注册及两种角色登录，从 JDK 25 模拟 125% 缩放启动时也通过相同检查。验证了学生和管理员的菜单差异、顶部快捷入口、发布横幅跳转、刷新、退出后移除旧页面，以及大小调整、最大化和恢复。
- 学生端先显示零值和空状态，再从独立测试数据库读取物品。复核了有图和分类占位图、未审核记录过滤、真实计数，以及最小窗口的两列排布。管理员端读取并核对了四项数据库指标。
- 下列截图来自实际运行的窗口，展示临时测试库的数据。

## 控制台提示与问题处理

| 现象 | 判断及处理 |
| --- | --- |
| 最小窗口初测时侧栏出现浅色滚动条 | 收紧菜单间距，为小屏幕需要滚动时配置深色轨道，复测了固定侧栏和两列内容布局 |
| JDK 25 提示 `SQLiteJDBCLoader` 调用了受到限制的 `System.load` | 属于较新 JDK 的原生访问兼容性提示，当前桌面流程和退出均通过。日常构建继续使用已验证的 JDK 21。若后续 JDK 强制限制原生访问，应按所用版本配置相应权限 |
| Maven 日志记录一次首页读取异常及异常栈 | 来自 `DashboardPageTest` 主动注入的读取失败，测试验证了错误提示与重试后恢复。正常桌面流程未出现该异常 |

## 本阶段边界及后续建议

发布及编辑、失物大厅搜索、智能匹配、认领及审核、消息通知、用户资料及管理、日志页面、系统设置和完整统计分析均从导航进入待开放页。

人工验收可在组员的显示器上复核连续 Tab、Enter 操作、跨屏缩放和更大的字号设置，并用独立测试库核对较长物品名称的呈现。第五阶段建议先完成寻物与招领发布、图片存储和失物大厅查询，沿用现有路由、公开展示模型与首页刷新机制。
