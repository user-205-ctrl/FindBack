# FindBack 第八阶段验收

第八阶段为既有 FindBack 系统增加界面一致性、使用细节和独立 Windows 发布方式。源码保留 Java 17、Swing、FlatLaf、SQLite、JDBC 和 Maven。第六阶段补充后的评分策略、阈值读取和候选筛选继续通过回归。业务状态和现有正式 SQLite 结构沿用前七阶段设计。

## 界面与交互变化

| 区域 | 原先表现 | 交付版 |
| --- | --- | --- |
| 全局控件 | 高度、焦点和状态色因页面而异 | 统一 FlatLaf 按钮、日期提示、状态徽标和可聚焦的眼睛按钮。 |
| 管理列表 | 表格样式和列宽分散，部分查询显示当前页行数 | 物品、用户及日志采用一致表头、悬停行、分页、紧凑状态标签和实际筛选总量。 |
| 失物大厅与记录 | 长名称和图片比例容易影响布局，操作样式不统一 | 固定卡片比例，保留完整名称提示；记录展示缩略图、状态和可执行动作。 |
| 发布与匹配 | 页面返回后草稿可能丢失，综合分容易读成概率 | 会话内保留草稿，替换前确认。综合分明确为推荐分，保留分级、理由和实际五维分数。 |
| 个人中心 | 资料字段横跨内容区，资料保存后重新加载时有短暂无内容 | 身份、业务数据、资料和安全四区。字段最大宽度 440，保存后直接更新当前卡片和导航身份。 |
| 统计与消息 | 统计口径常驻占空间，消息类型区分较弱 | 统计口径按需展开，增大指标层次，折线提示显示日期和数值。消息图标和已读文字反映真实状态。 |

[最终界面设计](final-ui-design.md) · [统计口径](statistics-design.md)

## 实测问题与解决过程

1. 发布页的返回操作直接调用表单重置，编辑入口也会覆盖已有状态。改为基于表单快照保留草稿，只有在明确放弃、替换或退出会话后清除。JUnit 和桌面发布流程都验证了页面切换后的保留行为。
2. 侧栏在取消选中时沿用动画，旧背景短期与新选中背景同时可见。取消选中时立即清除旧背景，保留正常悬停反馈。验证快速切换时只有一个选中项。
3. 第一轮整洁构建中，新增焦点色覆盖原品牌色，导致现有主题断言失败。恢复品牌焦点色并保留原断言。最终构建全部通过。
4. 实际桌面截取个人中心时，资料保存触发另一次刷新，身份更新已出现而卡片尚未填回。将资料写入和读回合并到同一后台任务，再一次更新现有界面。复验同时检查导航昵称和资料字段已更新。
5. 第六阶段曾出现 0 条推荐。旧类别筛选排除了一条招领，保留候选的名称得 50 分，地点别名未识别且得 0 分，综合 58.61 分。加入名称包含、校园同义词、地点别名及相关性检查后，同一候选复算为 86.11 分。本阶段沿用修复并完成回归。[原始排查与复算](stage-06-review.md#第六阶段补充验收)

## 业务与交付核对

学生入口涵盖首页、失物大厅、发布寻物和招领、智能匹配、我的发布、我的认领、消息与个人中心。管理端涵盖概览、信息和认领审核、物品和用户管理、数据分析、操作日志、消息、个人中心与系统设置。独立桌面回归与服务回归覆盖发布审核、认领核实、双方交接、通知、账号管理、统计及导出。数据库和图片以文件哈希复核，项目正式数据库、账号提示文件及图片在验收前后一致。

IDEA Maven 离线 `clean verify` 实际成功，**143 项测试、143 通过、0 失败、0 错误、0 跳过**。Windows ZIP 由应用 JAR、原版运行依赖、启动脚本和运行说明组成。解压到带中文和空格的目录，从外部工作目录启动，验证首次建库和演示重启。发布包无需预设管理员。桌面验收使用 JDK 25，生成 Java 17 字节码。

[测试报告及目标机抽检清单](final-test-report.md) · [Windows 构建与运行指南](release-guide.md)

## 实际文件

路径为相对项目根目录，Java 文件按包列出。

| 位置 | 本阶段文件 |
| --- | --- |
| 项目根目录及脚本 | 修改 `.gitignore`、`pom.xml`、`README.md`；新增 `run.bat`、`scripts/package-release.ps1` |
| `docs/` | 新增 `final-ui-design.md`、`final-test-report.md`、`stage-08-review.md`、`release-guide.md`、`course-knowledge-map.md` |
| `src/main/java/com/findback/` | 修改 `Main.java` |
| `dao/` | 修改 `OperationLogDao.java`、`UserDao.java`、`sqlite/SQLiteOperationLogDao.java`、`sqlite/SQLiteUserDao.java`；新增 `QueryRows.java` |
| `model/`、`service/`、`util/` | 修改 `DateRange.java`、`AdminService.java`、`ImageStorageService.java`；新增 `DemoData.java` |
| `ui/` 公共组件及窗口 | 修改 `AuthForms.java`、`AuthWindow.java`、`HeaderPanel.java`、`IconFactory.java`、`ItemUi.java`、`MainWindow.java`、`SidebarPanel.java`、`ThemeManager.java`、`UiLayout.java`、`WorkflowDialog.java`；新增 `Toast.java` |
| `ui/` 学生、共享业务 | 修改 `ClaimDialogs.java`、`ClaimsPanel.java`、`DashboardPanel.java`、`ItemCard.java`、`ItemDetailDialog.java`、`ItemPublishPanel.java`、`LostFoundHallPanel.java`、`ManagedItemsPanel.java`、`MatchingPanel.java`、`MessagesPanel.java`、`ProfilePanel.java` |
| `ui/` 管理页面与图表 | 修改 `AdminItemsPanel.java`、`AdminListPanel.java`、`OperationLogsPanel.java`、`StatisticsCharts.java`、`StatisticsPanel.java`、`UserManagementPanel.java` |
| `src/test/java/com/findback/` | 扩充 `service/ImageStorageServiceTest.java`、`service/ManagementWorkflowTest.java`；新增 `ui/FinalInteractionTest.java`、`util/DemoDataTest.java` |

## 交付边界与答辩

日期继续使用稳定的可键入控件。桌面程序的首次可执行交付条件已具备，最终人工验收应在目标 Windows 电脑复核显示设置、系统文件选择器、键盘操作、长描述和 Java 17 启动。草稿只在当前登录会话内保存。

[课程知识点及可讲解源码](course-knowledge-map.md) 涵盖接口、继承、多态、访问控制、文件读写、Swing、SwingWorker、JDBC 事务和 Java2D。第八阶段的源码与文档整理、回归执行、发布验证均获得 AI 辅助；提交记录与成员贡献以实际保存的记录为准。
