# FindBack 第七阶段验收报告

2026 年 12 月 8 日，Windows 本地验收。第七阶段新增了管理员物品管理、用户管理、数据分析、操作日志、全局匹配阈值配置，以及学生和管理员个人中心。物品发布、人工认领核实、双向交接和原匹配算法继续使用第六阶段的业务规则。

## 1. 文件清单

Java 路径以 `src/main/java/com/findback/` 为根，测试路径以 `src/test/java/com/findback/` 为根。

| 范围 | 新增 |
| --- | --- |
| `model` | `AuditEntry.java`、`DateRange.java`、`MatchThresholds.java`、`StatisticsData.java` |
| `dao`、`dao/sqlite` | `StatisticsDao.java`、`SQLiteStatisticsDao.java`、`SQLiteSettingsDao.java` |
| `service` | `AdminService.java`、`ManagementServices.java`、`ProfileService.java`、`SettingsService.java`、`StatisticsService.java` |
| `ui` | `AdminListPanel.java`、`AdminItemsPanel.java`、`UserManagementPanel.java`、`OperationLogsPanel.java`、`ProfilePanel.java`、`SettingsPanel.java`、`StatisticsPanel.java`、`StatisticsCharts.java`、`ExportDialog.java` |
| `util` | `CsvExport.java` |
| 测试 | `service/ManagementWorkflowTest.java`、`service/StatisticsServiceTest.java`、`util/CsvExportTest.java` |
| 文档 | `docs/admin-management-design.md`、`docs/statistics-design.md`、`docs/stage-07-review.md` |

| 范围 | 修改 |
| --- | --- |
| 入口及数据库脚本 | `Main.java`、`src/main/resources/schema.sql` |
| `dao`、`dao/sqlite` | `ItemDao.java`、`OperationLogDao.java`、`UserDao.java`、`SQLiteItemDao.java`、`SQLiteOperationLogDao.java`、`SQLiteUserDao.java` |
| `service` | `AuthService.java`、`ClaimService.java`、`DashboardService.java`、`ItemService.java`、`MatchService.java` |
| `ui` | `AuthWindow.java`、`MainWindow.java`、`HeaderPanel.java`、`SidebarPanel.java`、`ItemDetailDialog.java`、`ItemWorker.java`、`MatchingPanel.java`、`AdminDashboardPanel.java`、`DashboardPage.java`、`StatCard.java` |
| 测试及文档 | `dao/sqlite/SQLitePersistenceTest.java`、`README.md`、`docs/matching-algorithm.md` |

移除已无导航引用的 `ui/PlaceholderPanel.java`。启动时增量创建 `item_closures` 和 `match_settings`，使用现有的幂等建表脚本。已有 SQLite v2 表及数据保持兼容。构建日志、Swing 验收脚本、截图和验收 CSV 均位于忽略的 `target/`。

## 2. 管理功能和安全

管理概览的待审核、待处理认领、用户数和已完成归还卡片都可跳转。管理员能查看启事公开字段、发布者账号及审核历史。关闭动作需要明确原因和二次确认，受版本、状态及活跃认领约束。关闭、原因、站内通知和日志一起提交。用户管理仅能停用或恢复普通学生。旧学生会话在受保护服务调用时再次校验数据库状态。个人中心允许本人改昵称、联系方式及密码，密码更新使用原密码验证与 PBKDF2。

全局阈值可保存、重载和恢复为第六阶段的 60/85。默认权重、别名和硬性匹配条件沿用已验收的算法。日志管理支持筛选、分页、详情及导出。新日志以操作和编号为主，旧日志中的自由文本不会直接进入页面或导出。[后台架构、权限和事务](admin-management-design.md)

## 3. 图表与指标

数据分析中心显示累计寻物、招领、实际归还、招领归还率，以及待审核信息、待处理认领和用户数。折线图显示发布和实际归还趋势，环形图显示类别，横向柱状图显示遗失地点排行和状态分布。支持 7 天、30 天、全部时间及自定义。图表采用 Java2D 抗锯齿绘制，并提供悬停数值。统计和操作日志均支持 UTF-8 CSV 导出及覆盖确认。

启事按发布时间统计，日期范围包含两端。实际归还按最后一方确认时间并按招领编号去重。归还率以选定发布期间内当前已发布、认领核实中、已找回的招领为分母，其中实际已归还的为分子。无有效招领时显示「暂无数据」。[详细统计口径与图表原理](statistics-design.md)

## 4. Java 知识点

| 知识点 | 实现位置 |
| --- | --- |
| 接口、依赖复用 | `AdminService` 通过已有 DAO 接口查询及管理，`StatisticsDao` 提供独立的统计访问。[AdminService.java](../src/main/java/com/findback/service/AdminService.java) · [StatisticsDao.java](../src/main/java/com/findback/dao/StatisticsDao.java) |
| JDBC 聚合、读写事务、条件更新 | `SQLiteStatisticsDao.read` 聚合并补齐日期，`SQLiteItemDao.closeByAdministrator` 检查原状态和版本。[SQLiteStatisticsDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteStatisticsDao.java) · [SQLiteItemDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteItemDao.java) |
| 泛型、集合、日期、记录类 | `AdminListPanel<T>` 复用列表逻辑，`StatisticsData` 保留日期和指标快照。[AdminListPanel.java](../src/main/java/com/findback/ui/AdminListPanel.java) · [StatisticsData.java](../src/main/java/com/findback/model/StatisticsData.java) |
| 绘制、几何与悬停命中 | `Plot.paintComponent`、折线坐标换算、环形扇区减法和柱条热点。[StatisticsCharts.java](../src/main/java/com/findback/ui/StatisticsCharts.java) |
| SwingWorker 与 GUI 事件 | `StatisticsPanel.refresh` 查询并渲染统计，用户管理使用选中行和确认事件触发后台写入。[StatisticsPanel.java](../src/main/java/com/findback/ui/StatisticsPanel.java) · [UserManagementPanel.java](../src/main/java/com/findback/ui/UserManagementPanel.java) |
| 字符凭据、异常处理及 Java IO | `ProfileService.changePassword` 检查原密码，`CsvExport.write` 负责 UTF-8、转义及确认覆盖。[ProfileService.java](../src/main/java/com/findback/service/ProfileService.java) · [CsvExport.java](../src/main/java/com/findback/util/CsvExport.java) |

## 5. 实际构建与测试

使用 Oracle JDK 25 与 IDEA 内置 Maven 3.9.16，依赖从项目内 `.maven-cache` 离线解析，Maven 目标为 Java 17。复验前六阶段基线 115 项，全部通过。最终构建信息见下。

最终构建于 19:11:31 完成。Maven 编译 113 个主源码、19 个测试源码，生成 `target/findback-1.0-SNAPSHOT.jar`。读取 Main.class 核对字节码版本为 61。

| 测试范围 | 通过 | 失败 | 错误 | 跳过 |
| --- | ---: | ---: | ---: | ---: |
| 前六阶段回归 | 115 | 0 | 0 | 0 |
| 后台权限、管理事务、资料及配置 | 13 | 0 | 0 | 0 |
| 统计、日期、历史归还去重和导出 | 5 | 0 | 0 | 0 |
| CSV 编码、公式文本及文件覆盖 | 3 | 0 | 0 | 0 |
| **合计** | **136** | **0** | **0** | **0** |

数据测试使用项目内隔离的临时数据库。测试注入的审计失败触发回滚，关闭状态、关闭记录和通知均保持未写入。上线前复算的归还口径与管理概览对齐，对待审核或被驳回的异常历史招领不计归还。

## 6. 导航完成情况

| 角色 | 可用导航 |
| --- | --- |
| 学生 | 首页概览、失物大厅、发布寻物、发布招领、智能匹配、我的发布、我的认领、消息中心、个人中心 |
| 管理员 | 管理概览、信息审核、认领审核、物品管理、用户管理、数据统计、操作日志、系统设置、个人中心 |
| 顶栏 | 两种角色均有消息入口、个人中心入口以及对应页面的刷新按钮 |

第六阶段的审核、认领和归还仍走原有流程。第七阶段新增主要入口全部连接真实服务。

## 7. 桌面验证

通过本地真实 Swing 窗口，在 Windows 150% 缩放和 1000 × 650 最小窗口下，用两个学生和一个管理员的隔离账号执行桌面验收。

- 管理概览显示真实计数和七天趋势，信息审核快捷入口可跳转。物品管理从列表打开详情，填写关闭原因并在二次确认后保存。
- 学生账号停用和恢复后状态标签更新。数据分析中心可切换自定义日期，折线悬停显示日期及具体计数，分类环形和地点柱状图可见。统计报表和操作日志通过文件选择器成功导出，并检查了实际 CSV 内容。
- 保存阈值为 66/91 后通过独立连接读到该值，执行恢复后读到 60/85。学生及管理员修改昵称后，顶部和侧栏更新。
- 学生用错误原密码提交时收到拒绝，密码框清空。换用正确原密码后保存，退出并用新密码重新登录。招领发布者收到关闭消息，并在本人详情查到关闭原因。
- 打开并检查了已有失物大厅、两类发布页、我的发布、我的认领、消息中心、智能匹配和管理员认领审核入口。

## 8. 遇到的问题与处理

- 初次全量测试中原持久化测试的表清单只列五张业务表。更新清单纳入新增两表，并保留其重复初始化、旧记录读取断言。
- 首轮桌面验收发现最小窗口下概览卡片按钮发生文字截断，测试脚本也曾在设置保存后的异步重绘前定位到旧控件。缩短按钮、恢复概览滚动位置，复验脚本等待新控件出现后继续。
- 历史认领的实际归还时间可能缺失。统计使用双方确认或明确的完成日志确定时间，保留未知日期记录的全部时间统计口径。关联寻物和重复认领均按招领编号去重。
- 已有旧日志可能含解除锁定时的自由文本。日志页面和 CSV 统一使用安全投影，且新版解除日志只写认领编号。旧业务原因留存在认领审核记录。

正式数据库的 SHA-256 前后一致，账号记忆文件及现有图片保留。正式库的第七阶段新表将在打开新版应用时创建。业务和桌面验证均使用独立数据库。

## 9. 尚需人工验收与第八阶段建议

- 用实际校园数据复核多页表格、复杂地点名称、不同日期范围及长期趋势的可读性。
- 在其他显示器及 DPI 上验证长文本、焦点顺序、键盘导航和状态色对比度。
- 用实际使用的表格软件打开 CSV，复核中文、长文本、换行、文件覆盖确认和被占用文件的反馈。
- 用实际待交接记录复核管理员关闭锁定启事时的提示和转入认领审核的人工处理步骤。关闭限制和事务约束已由自动化测试覆盖。
- 第八阶段可统一管理员表格列宽、统计区块密度和图例间距，并补充手工验收记录。本阶段的范围包括阈值设置及 CSV 导出，数据库备份留作可选扩展。
