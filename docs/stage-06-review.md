# FindBack 第六阶段验收报告

2026 年 12 月 8 日，Windows 本地验收。

第六阶段打通了学生发布、管理员审核启事、智能匹配、提出认领、管理员核实、交接双方分别确认以及消息回查。已有发布、认证、权限、公开查询和图片存储继续使用原有分层和界面主题。物品详情改为左右分栏，照片区域约占 43%，支持按比例预览及放大查看完整的存储图。大厅展示搜索总数，缩略图兼顾竖图，个人发布列表显示图片和状态标签。

## 1. 文件清单

以下 Java 路径相对于 `src/main/java/com/findback/`。测试路径相对于 `src/test/java/com/findback/`。

| 目录 | 新增文件 |
| --- | --- |
| `model` | `MatchResult.java` |
| `service` | `MatchStrategy.java`、`WeightedMatchStrategy.java`、`MatchService.java`、`ClaimService.java`、`NotificationService.java` |
| `ui` | `MatchingPanel.java`、`ClaimsPanel.java`、`ClaimDialogs.java`、`WorkflowDialog.java`、`MessagesPanel.java` |
| 测试 | `service/WeightedMatchStrategyTest.java`、`service/ClaimWorkflowTest.java`、`dao/sqlite/ClaimMigrationTest.java` |
| `docs` | `matching-algorithm.md`、`claim-workflow.md`、`stage-06-review.md` |

| 目录 | 修改文件 |
| --- | --- |
| 入口 | `Main.java` |
| `dao` | `ClaimDao.java`、`ItemDao.java`、`NotificationDao.java`、`UserDao.java` |
| `dao/sqlite` | `SQLiteClaimDao.java`、`SQLiteItemDao.java`、`SQLiteNotificationDao.java`、`SQLiteUserDao.java` |
| `model` | `ClaimRequest.java`、`ItemPage.java`、`Notification.java` |
| `service` | `AuthService.java`、`ItemService.java`、`ImageStorageService.java` |
| `ui` | `AuthWindow.java`、`HeaderPanel.java`、`ItemCard.java`、`ItemDetailDialog.java`、`ItemPublishPanel.java`、`ItemUi.java`、`LostFoundHallPanel.java`、`MainWindow.java`、`ManagedItemsPanel.java` |
| `util` | `DatabaseInitializer.java`、`DatabaseUtil.java` |
| 测试 | `service/ItemServiceTest.java` |
| 项目根目录 | `README.md` |

## 2. 匹配实例

名称、类别、地点、时间和公开描述权重分别为 30%、25%、20%、15%、10%。第六阶段初版以名称 Jaccard 得 75 分，「蓝色钥匙」与「蓝色钥匙串」在同类、地点包含、晚一天拾取且公开描述相同的示例中综合得 88.0 分。补充修订按完整名称包含给 85 分，示例综合分升为 **91.0**。当前推荐默认 60 分，高度匹配为 85 分，页面最多展示 20 条。[公式、阈值、排序和类图](matching-algorithm.md)

## 3. 认领状态

- 待审核的申请可以被申请人撤销，也可由管理员通过或驳回。
- 审核通过后，招领进入认领核实中，申请进入等待交接，同时处理竞争中的待审核申请。
- 先确认的一方会留下时间记录，招领继续锁定。第二方确认后，申请改为已归还，招领及仍有效的关联寻物改为已找回。
- 交接失败时管理员可填写原因解除锁定，原申请保留审核意见及已有确认记录。完成后再确认会被拒绝。[权限与状态图](claim-workflow.md)

## 4. 防冒领

新招领或编辑招领时验证隐藏特征，拒绝空白和占位文本。审核面板并列显示留存特征和认领证明，并提供关联寻物及审核意见。历史招领缺少有效特征时提示通过其他有效证明人工核实。管理员确认后才能通过。普通用户能看本人的证明，招领发布者只能看交接状态，公开详情和匹配中没有隐藏验证字段。

## 5. 数据库与事务

库版本由 1 升至 2，`claims` 添加两方可空确认时间，`notifications` 添加相关启事、认领编号和匹配去重键。已有记录、已读状态和照片按原样保留。SQLite 写事务先锁定再进行权限和状态检查，条件更新核对原状态和确认时间。审核、竞争驳回、启事状态、日志及消息一起提交。归还流程按同样边界读取及更新双方记录。首页按实际归还的招领物品去重统计。[数据库迁移与事务](claim-workflow.md#sqlite-与事务)

## 6. 消息

启事审核通过和驳回、双方高度匹配、新认领申请、认领审核通过和驳回、归还确认提醒及归还完成会创建消息。解除交接也会通知双方。一个匹配组合对每个接收者只写一条推荐消息。顶部未读数在页面切换、刷新和本地操作后更新，并每 15 秒读取一次。消息列表支持筛选未读、单条或全部标记已读，相关记录经服务层检查后打开。

## 7. Java 课程知识点

| 知识点 | 实现位置 |
| --- | --- |
| 接口、抽象类和多态 | `MatchStrategy.score` 定义策略接口，`WeightedMatchStrategy` 实现加权评分；`Item` 与 `LostItem`、`FoundItem` 展示抽象类及子类。[MatchStrategy.java](../src/main/java/com/findback/service/MatchStrategy.java) · [Item.java](../src/main/java/com/findback/model/Item.java) |
| 集合、字符串与日期算法 | `normalize` 按 Unicode 码点规范化；`bigrams`、`similarity` 用 Set 计算 Jaccard；`score` 使用 LocalDate 与 ChronoUnit。[WeightedMatchStrategy.java](../src/main/java/com/findback/service/WeightedMatchStrategy.java) |
| Comparator | `ORDER` 按综合分、发布时间、编号依次比较；`match` 过滤及限制结果数。[MatchService.java](../src/main/java/com/findback/service/MatchService.java) |
| 参数化 JDBC 和异常处理 | `SQLiteClaimDao.transition` 使用 PreparedStatement 更新原状态匹配的记录；`ClaimService` 校验权限与状态。[SQLiteClaimDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteClaimDao.java) · [ClaimService.java](../src/main/java/com/findback/service/ClaimService.java) |
| JDBC 事务 | `inWriteTransaction` 与 `review`、`confirmReturn` 组合写入，共用连接并回滚失败操作。[DatabaseUtil.java](../src/main/java/com/findback/util/DatabaseUtil.java) · [ClaimService.java](../src/main/java/com/findback/service/ClaimService.java) |
| SwingWorker 与事件监听 | `ItemWorker.start` 在后台查库、评分及加载图片，`done` 在 EDT 处理仍有效的回调，按钮和筛选器监听器触发查询。[ItemWorker.java](../src/main/java/com/findback/ui/ItemWorker.java) · [MatchingPanel.java](../src/main/java/com/findback/ui/MatchingPanel.java) · [ClaimsPanel.java](../src/main/java/com/findback/ui/ClaimsPanel.java) |

## 8. 编译与测试

使用本机 Oracle JDK 25 和 IntelliJ IDEA 内置 Maven 3.9.16，项目依赖使用 `.maven-cache` 离线读取。编译命令为 `mvn -o -B -ntp "-Dmaven.repo.local=.maven-cache" "-Djava.awt.headless=true" verify`，核对字节码版本为 61（Java 17）。第五阶段基线重新执行，81 项通过。第六阶段于北京时间 12:05:29 构建成功，共编译 91 个主源码文件和 15 个测试源码文件。

| 范围 | 测试数 | 通过 | 失败 | 错误 | 跳过 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 前五阶段回归 | 81 | 81 | 0 | 0 | 0 |
| 加权匹配策略 | 5 | 5 | 0 | 0 | 0 |
| 认领、推荐与消息集成 | 18 | 18 | 0 | 0 | 0 |
| 版本 1 到 2 兼容迁移 | 1 | 1 | 0 | 0 | 0 |
| **合计** | **105** | **105** | **0** | **0** | **0** |

集成测试使用独立临时库，覆盖同一账号并发申请、管理员并发审批、竞争驳回、第一方确认、双方归还、重复确认、失效关联、异常解除、审核与归还日志失败回滚、两边推荐消息去重以及消息和认领隐私。

## 9. GUI 验证

在真实 Windows Swing 窗口、150% 缩放和 1000 × 650 最小窗口设置下，通过自动触发界面控件进行桌面验收。运行使用单独 SQLite 文件和图片目录。两个学生和一个管理员完成以下操作。

1. 学生从发布页面提交寻物和招领，通过文件选择器上传纵向照片；管理员从信息审核分别通过。
2. 学生打开智能匹配，看到系统计算的 94.0% 以及明细。公开详情成功显示纵向图及原图放大入口，隐藏特征未显示。从匹配详情发起认领时自动选中本人的寻物启事。
3. 管理员查看隐藏特征和认领证明，勾选人工核实并通过。学生再次匹配时，已锁定的招领不再推荐。
4. 认领者先确认收到，页面仍显示等待发布者确认；发布者确认交付后，招领进入找回状态，首页归还数为 1。关联寻物的状态同步由业务测试验证。
5. 消息中心收到匹配和归还通知，点击可查看认领记录。执行全部标记已读后，顶部未读数清除。

核对正式 `data/findback.db`、账号记忆文件及两张现有图片的 SHA-256，验证前后相同。数据库版本升级在隔离数据库中验证，正式库将在应用后续实际打开时执行同一套迁移。

## 10. 遇到的问题和处理

| 问题 | 处理 |
| --- | --- |
| 沙箱内 JVM 无法读取 IDEA Runtime 的 Java 安全配置 | 使用原有 IDEA Maven 和当前安装的 Oracle JDK 25，授权运行项目内离线构建，Java 17 编译目标保留 |
| SQLite 默认延迟事务可能在读取后遇到写竞争，而 JDBC 在 `commit()` 后会启动下一事务 | 为业务写入使用 IMMEDIATE 事务，提交后释放连接；用并发提交与并发审批测试核对唯一有效结果 |
| 老库缺少交接确认列与消息关联字段 | 使用可空列增量迁移并保留旧行，重复启动后仍能读取历史消息和认领 |
| 详情页原有图片容器偏矮，部分进度符号在 Windows 中文字体下缺字 | 调整双栏图片高度和弹窗尺寸，改用主题色步骤标签，复跑桌面流程 |
| JDK 25 提示第三方 SQLite JDBC 原生接口访问；测试中有一个既有用例预期触发首页读取失败 | 根据测试汇总和进程退出码核对通过结果，保留原始日志 |

## 11. 尚需小组人工验收

- 使用实际物品和线下交接核对管理员的人工凭据判断、解除锁定原因，以及归还前后双方看到的状态。桌面验收使用独立测试记录，真实线下交付由参与者完成。
- 在其他缩放比例、显示器、键盘操作路径以及长审核意见、多条消息的场景复核可读性。审核驳回、撤销后重提、异常解除和事务失败已通过自动化业务测试，可在小组演示时补走对应界面。

## 第六阶段补充验收

故障排查对一条已发布启事及其候选做了 SQLite 只读复算，连接设置了 `query_only=1`。下文将主要候选记为 A，仅保留验证所需的筛选数量和评分。正式库的 SHA-256 前后一致。

### 0 条推荐的原因

原版候选 SQL 返回其他学生发布的 **1 条**启事，即候选 A。原算法的名称二元组给出 50 分，地点比较无法识别同类场所的不同称呼，给出 0 分。类别相同得 100 分，同一天得 100 分，公开描述相似度为 36.11 分，综合 **58.61**。该分数低于原阈值 70，也低于新版默认阈值 60。另一条招领先前在 SQL 中因类别不同被排除。

以下数量按逐条叠加查询条件的逻辑顺序计算。新版最后两步使用实际 Java DAO 和策略复算。

| 过滤阶段 | 原版剩余 | 新版剩余 |
| --- | ---: | ---: |
| 所选启事以外的记录 | 2 | 2 |
| 相反类型 `FOUND` | 2 | 2 |
| 已公开 `PUBLISHED` | 2 | 2 |
| 其他发布者 | 2 | 2 |
| 启用的发布者，新版同时要求学生身份 | 2 | 2 |
| 无已通过或已归还的认领 | 2 | 2 |
| 类别条件，原版要求相同，新版进入评分 | 1 | 2 |
| 日期方向及容差 | 1 | 2 |
| 名称或描述相关性，新版独立检查 | 1 | 1 |
| 默认综合分阈值 | **0** | **1** |

| 候选与版本 | 名称 | 类别 | 地点 | 时间 | 公开描述 | 综合分 | 决定 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| 候选 A，原版 | 50 | 100 | 0 | 100 | 36.11 | 58.61 | 低于 70 |
| 候选 A，新版 | 85 | 100 | 85 | 100 | 36.11 | **86.11** | 高度匹配 |
| 另一条招领，原版 | — | — | — | — | — | — | 类别不同，评分前被排除 |
| 另一条招领，新版 | 0 | 40 | 0 | 100 | 3.85 | 25.38 | 名称和描述相关性不足，同时低于 60 |

检查了枚举与 SQLite 状态值，寻物选中项的编号由 `MatchingPanel` 传给 `MatchService`。原版查询以 `LOST` 查 `FOUND`，同日满足拾取日大于等于遗失日。两条对向记录均通过其他发布者、启用状态检查。评分各项使用 0–100 分，按原五项权重加权。新版桌面验证切换两条寻物启事后得到各自的结果，后台回调及默认、放宽状态均正确刷新。

### 源码改动

| 文件 | 修改 |
| --- | --- |
| `config/MatchConfig.java` | 集中配置权重、同义词、地点别名、日期容差和各阶段阈值 |
| `service/MatchStrategy.java`、`service/WeightedMatchStrategy.java` | 计算名称包含、二元组与编辑相似度、楼层差异，并判断文字相关性 |
| `service/MatchService.java`、`dao/sqlite/SQLiteItemDao.java` | 类别差异进入评分，查询方向允许一天误差。默认、放宽和高度匹配沿用相同资格及相关性检查 |
| `ui/MatchingPanel.java` | 功能说明、动态阈值、推荐分类与数量、评分明细和临时放宽入口 |
| 测试 | 新增 `MatchServiceTest.java`，更新 `WeightedMatchStrategyTest.java`、`ClaimWorkflowTest.java` |

另更新 [README](../README.md) 和 [匹配算法文档](matching-algorithm.md)。

### 编译与桌面复验

于 18:26:26 使用本机 JDK 25、IDEA 内置 Maven 3.9.16 和项目缓存离线完成 `verify`，编译目标为 Java 17。总计 **115 项测试通过，失败、错误、跳过均为 0**。其中新增 8 个独立 SQLite 匹配测试和 2 个算法边界测试，原 18 项认领、审核、归还及消息集成测试全部通过。正式库和已有业务数据均未写入。

使用独立临时库打开真实 Windows Swing 窗口，在 150% 缩放和 1000 × 650 窗口下切换两条寻物，验证了自行车 92.5 分的推荐、评分明细、默认无结果、放宽后显示 55.0 分结果，以及切回另一启事时恢复 60 分。

正式库只进行了只读计算。新版应用显示的推荐分数按一位小数将候选 A 的结果呈现为 86.1 分。
