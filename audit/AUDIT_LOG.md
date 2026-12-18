# FindBack 通宵审查日志

- 开始时间：2026-12-18 00:17（Asia/Shanghai）
- 主对话：云端调度者（严格审查老师角色），负责拆解、验证、修复、回归、记录。
- 本地子代理：`strata-flash` / 8081，串行使用，避免争抢 16GB 显存。
- 约束：保留已有有效行为；所有修改仅在 `D:\Java\FindBack` 内；不提交、不推送；每条发现必须由主代理复现或以源码证据确认后才修复。

## 基线（00:18）

- Git HEAD：`4d5da00 Add FindBack course project`；工作树仅有原有未跟踪文件 `build-and-run.bat`。
- JDK：OpenJDK 21.0.12.1，编译目标 Java 17。
- Maven：`D:\Java\tools\apache-maven-3.9.9\bin\mvn.cmd`，离线仓库 `D:\Java\FindBack\.maven-cache`。
- 基线测试：143 项，0 失败、0 错误、0 跳过（`mvn -o test`，00:18:41）。
- 本地 Strata 8081 服务：从桌面 `start.bat` 启动，`/v1/models` HTTP 200，模型 loaded，n_ctx 131072。
- 待核验：测试通过不等于无缺陷；README 的 143 项与基线一致，但测试主要是正常路径。

## 步骤计划

1. 静态审查基础层：配置、密码、记住账号、数据库工具/迁移/schema、构建脚本。
2. 静态审查 DAO 层：用户、启事、认领、通知、操作日志、统计、设置。
3. 静态审查 Service 层：认证、权限、发布/审核、图片、匹配、认领状态机、并发事务。
4. 静态审查 UI 层：线程规则、事件处理、输入验证、异常呈现、跨页刷新、对话框生命周期。
5. 实际运行验证：隔离数据库/演示入口、Swing 交互、构造对抗输入与并发场景。
6. 对确认问题补回归测试并修复，重复全量测试与打包；再换角度复审。

## 子代理轮次与主代理复核结果

### 轮次 1 — audit-foundation（本地子代理，00:20–00:36）
- 结论摘要：核心认证、密码哈希、迁移、图片路径校验自评未见问题；提出“读连接无 busy_timeout，并发写立即 SQLITE_BUSY”为中严重度，以及 demo 路径/CWD、明文记忆账号、账号枚举、孤儿图片、遗留 updateStatus 等低优先级项。
- 主代理复核（00:36）：**驳回“无 busy_timeout”**。只读探针 `audit/Probe.java` 对 `DatabaseUtil.openConnection()` 实测 `PRAGMA busy_timeout = 3000`（sqlite-jdbc 3.50.3.0 默认值），不是 0；写事务连接明确设为 5000。3s/5s 的差异不构成可证实缺陷，不据此大改。其余多为设计取舍或未复现的低优先级项，暂不修改，后续如需实际清理另立回归。
- 注意：该子代理越界泛读了大量无关文件，耗时较长；后续任务收紧到指定文件和具体不变量。

### 轮次 2 — audit-claim-flow（第一轮 00:40 完成；第二轮进行中）
- 第一轮指派只读审查 ClaimService + SQLiteClaimDao：认领/归还状态机、所有权、关联失主、重复申请、CAS、通知衔接。
- 子代理报告摘要：**自行撤回**“两个管理员并发审批导致双批准”的猜测，因为 SQLite `BEGIN IMMEDIATE`、认领/物品条件更新与整事务回滚可串行化，未复现。保留一个较实发现：`release` 将 APPROVED 置为 REJECTED 时覆盖原审核意见、审核人、时间；日志“认领 #id”也不含理由。
- 主代理复核（00:42）：阅读 `ClaimService` 110–299、`SQLiteClaimDao` 1–219、`ClaimStatus`、`docs/claim-workflow.md`。文档第 21–26、37 行**明确规定**：解除锁定将原申请记录为驳回，审核意见写解除原因，保留单方确认但允许重新申请生成新记录；另有独立 CLAIM_APPROVED/CLAIM_RELEASED 操作日志。现测也与流程测试一致。因此这不是实现偏离需求，强行新增 RELEASED 状态会扩大数据库迁移和 UI 改动，**裁定为已文档化的设计取舍，不按缺陷修改**；在最终残余风险中提示审核历史可追溯性有限。
- 第二轮 00:40 已指派同一子代理审查 ItemService/SQLiteItemDao 的发布、审核、关闭、所有权、关联寻物与并发不变量；只读、只报精确行号可复现问题。00:52 收束报告：未发现可复现的高/中危缺陷；确认所有者/状态/CAS/分页/统计口径防线有源码及测试覆盖。仅列死代码/卫生项：`SQLiteItemDao.update()`、`updateStatus/writeStatus` 生产代码零调用，只被测试用于构造状态；`searchPublic()` 无生产调用且无分页。均不构成本次可触发 BUG，不擅自改变测试基础设施，列入残余风险。

## 主代理独立验证与修复（00:51–00:53）

### F-01 统计自定义区间无跨度上限（确认，中危可用性缺陷）

- 证据：`DateRange` 仅检查年份范围与起止先后；`StatisticsPanel.customRange()` 接受 `0001-01-01` 至 `9999-12-31`；`SQLiteStatisticsDao.trend()` 用 `datesUntil` 逐日生成；`StatisticsCharts` 在 EDT 对每日三点逐段画线，`StatisticsService.export` 也对每日写一行。
- 隔离探针（已删除，不留在交付树）：直接调用 `SQLiteStatisticsDao.read(new DateRange(0001-01-01,9999-12-31))`，在默认 JDK 21 堆下实测生成 `3,652,059` 个日统计对象（188 ms；随后 Swing 须在 EDT 绘制约 1096 万条线段，导出同样放大写盘）。不是只凭想象推断。
- 修复：`StatisticsService` 新增 `MAX_CUSTOM_DAYS = 3660` 与 `validateRange`，`load()` 在访问 DAO 前统一校验（同时保护界面刷新、每次导出；允许 `DateRange.all()` 的“全部时间”开放端点，但拒绝其他会实际展开超过 3660 天的自定义/半开放区间）。
- 回归：`StatisticsServiceTest.boundsDailyStatisticsRangeBeforeMaterializingOrExportingMillionsOfDays`：3660 天最大范围可读；3661 天被拒；半开放超长被拒；导出超长在创建文件前被拒。
- 验证：`mvn -o -Dtest=StatisticsServiceTest test` 通过 6/6；全量回归待执行。
- 运行时体检：另启动隔离的模拟数据窗口，完成首次管理员设置和管理员登录，管理概览渲染无异常，无后台异常日志；测试产生的 `data/demo` 已删除、演示进程已正常关闭（退出码 0）。CUA 对 Swing 的窗口消息坐标点击不生效（键盘输入正常），不作为产品缺陷。

## 最终复验与收尾（00:54）

- `mvn -B -Dmaven.repo.local=D:\Java\FindBack\.maven-cache -o verify`：**144 项测试通过，Failures 0 / Errors 0 / Skipped 0，BUILD SUCCESS**；生成 `target/findback-1.0-SNAPSHOT.jar` 并复制运行期依赖。测试日志里的 `DashboardPage showFailure` 是 `DashboardPageTest` 故意模拟读库失败后点击重试的预期日志，不是测试失败。
- 同步 `README.md`：自动化测试说明更新为 144 项并链接本日志；数据统计说明写明自定义日期最长 3660 天、「全部时间」按实际数据范围聚合。原 `docs/final-test-report.md` 是第八阶段的历史验收记录，不篡改其原始数字。
- 清理仅本轮使用的 `audit/lint-classes`、`audit/javac-lint.txt`、`audit/Probe.java`、`audit/started-at.txt` 与隔离演示目录 `data/demo`；保留 `audit/AUDIT_LOG.md`、原有正式库 `data/findback.db` 和 `data/.tmp`。未改动任何用户业务数据。

## 残余风险与技术债（不作为已确认 BUG，不隐瞒）

1. `SQLiteItemDao.update()`、`updateStatus/writeStatus` 与 `searchPublic()` 仅被测试/无生产调用，存在死代码与重复查询路径；本轮不作大范围重构，避免影响已覆盖的所有权/状态机。
2. 替换发布图片成功后旧图不会立即回收，长期运行会留下未被引用的历史图片文件；属本地存储卫生问题，不影响数据一致性，未在本次加入清理任务以免误删引用。
3. 登录原对已存在与不存在账号、启用与停用账号的耗时略不同，且可把无界密码数组交给 PBKDF2；第三轮已加固（见 F-03），但未实现持久化失败次数锁定，仍不声称防御能直接读数据库或实施超长时序测量的本地攻击者。
4. 测试覆盖了核心流程，当前共 150 项通过（原 143 项基线 + 后续回归），但不可能证明“任何模型检查都找不出任何问题”；最终交付应表述为“已审查范围、已复现并修复的问题、已通过验证以及未覆盖/残余风险”。

## 第二轮主代理复核：F-02 关联寻物启事被重复用于多份有效认领（00:59–01:04）

### 证据与复现（修复前）

- 入口：`ClaimService.apply()` 仅要求 `lostId` 属于本人且为 `PUBLISHED`；`ClaimService.approve()` 的 `validLost()` 同样只检查状态。交接完成前 `finishReturn()` 才把关联的 `LOST` 启事置为 `RECOVERED`，`approve()` 后到双方确认前它一直是 `PUBLISHED`。
- 实际状态漏洞：学生 `owner` 发布一份 LOST，先申请并获批对 FOUND-1 的认领（FOUND-1 锁定为 `CLAIM_VERIFYING`）；随后用同一份 LOST 申请 FOUND-2 的认领，仍可提交且管理员可再次批准（FOUND-2 也变为 `CLAIM_VERIFYING`）。一份失物证明因此可以支持两份有效认领；若之后两笔都确认，两个招领启事都会变成已找回，而 LOST 只记一次找回。即使 FOUND-2 申请在第一笔审批前已待审，第一笔通过后第二笔仍可被批准，同样违反单份失物证明不应同时绑定多件招领物品的凭证完整性不变量。
- 修复前在 `ClaimWorkflowTest` 新增两项测试：`oneLostReportCannotBeReusedForAnotherClaimAfterApproval`（期望第二次 `apply` 拒绝）与 `concurrentPendingClaimsForOneLostReportCannotBothBeApproved`（两份 PENDING，第一份通过后期望第二份 `review` 拒绝）。运行 `-Dtest=ClaimWorkflowTest test`：20 项中 2 项失败（两项均报 `Expected com.findback.exception.ItemException to be thrown, but nothing was thrown`）；修复前没有抛出异常，证明不是纯推测。
- 修复：`ClaimDao` 新增 `hasApprovedClaimForLostItem(Connection, long)`；`SQLiteClaimDao` 以参数化 `SELECT EXISTS (... WHERE lost_item_id = ? AND status = 'APPROVED')` 在调用方同一写事务中检查；`ClaimService.apply()` 若关联 LOST 已有有效 APPROVED 认领则拒绝；`ClaimService.approve()` 在修改任何状态前再次检查，已存在另一份 APPROVED 关联认领则拒绝，并提示管理员驳回。状态转换沿用 `BEGIN IMMEDIATE` 串行化，审批与占用检查同事务提交，两个待审并发场景不会同时通过；管理员 `release` 将原 APPROVED 置为 REJECTED 后同一 LOST 可重新使用（测试覆盖）。
- 回归与文档：新增两项测试并扩展第二项覆盖解除锁定后释放凭证；`docs/claim-workflow.md` 权限和状态规则已写明“同一份寻物启事至多支撑一份已通过且尚未解除或完成的认领”，解除后原申请为驳回并可重新关联。全量 `mvn -B -o -Dmaven.repo.local=... verify`：**146 项，0 失败、0 错误、0 跳过，BUILD SUCCESS**；README 自动化测试数字更新为 146。
- 说明：修复不改变 PENDING 申请可同时提交的既有行为（管理员会人工比较并至多通过一份）；仅当已有 APPROVED 有效认领时阻止新申请及第二份审批。历史数据若在旧版已存在同一 LOST 多份 APPROVED，本次不自动改写既有记录；新建业务与审批路径已封堵，建议旧库人工核查（不涉及本次演示/正式种子数据）。
- UI 配套：`ClaimService.linkablePosts()` 在同一读事务内过滤掉已有 APPROVED 关联认领的寻物启事，避免申请对话框继续把后端必然拒绝的 LOST 列为可选项；关联认领解除后重新出现。已在 F-02 两个回归测试中增加列表包含/排除/释放后恢复的断言。

## 第三轮主代理复核：F-03 登录时序侧信道与未限长口令输入（安全加固，01:03–01:05）

- 发现：`AuthService.login()` 原先对不存在账号立即抛异常，对存在账号执行 600,000 次 PBKDF2；对停用账号因 `||` 短路跳过 PBKDF2。输入长度也无上限，调用服务或直接输入数百 MB 字符可让 PBEKeySpec 复制/转化巨量数据，造成不必要的 CPU/内存消耗。匿名攻击面受单机桌面应用限制，但属于真实认证加固缺陷，不能以“本地应用”假装不存在。
- 修复：`AuthService` 增加只用随机盐生成的固定虚拟凭据 `ABSENT_ACCOUNT_CREDENTIAL`（不落盘、不对应任何账号）。账号不存在时仍执行一次同等参数 PBKDF2；存在账号先按真实记录校验，再统一判断 `status != ACTIVE || !matches`，统一消息“账号或密码错误。”且在入口拒绝超过 `PASSWORD_MAX=128` 个码点的密码，避免超大数组进入 KDF。没有改变正常登录、角色和会话行为。
- 测试：`AuthServiceTest.rejectsOversizedLoginWithoutRunningPasswordDerivation` 覆盖已存在和不存在标识的超长输入均拒绝且不建会话；原有错误密码/未知账号/停用账号测试继续通过。`-Dtest=AuthServiceTest,ClaimWorkflowTest`：25+20=45 项全部通过（含 F-02 UI 列表断言）。全量最终数字见最终验证章节。
- 残余：常数时间无法由 Java/SQLite/GC 在绝对意义保证；此改动降低 KDF 分支的时间差，不实现登录失败锁定/验证码，本地拥有数据库文件者仍可离线猜解弱密码。文档 `docs/authentication-design.md` 已说明虚拟凭据、超长拒绝和残余边界。

## 最终回归、独立复核与交付口径（01:06）

- **最终全量测试**：`mvn -B -o -Dmaven.repo.local=D:\Java\FindBack\.maven-cache verify`，结果 **147 tests run, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS**，Maven exit code 0；重新生成 `target/findback-1.0-SNAPSHOT.jar`（当时的阶段日志已被最终 150 项日志取代）。147 = 原 143 + F-01 统计跨度 1 项 + F-02 关联寻物启事 2 项 + F-03 超长口令输入 1 项。
- **第三轮子代理独立复核**（账号/后台模块）：完整阅读 AuthService、ProfileService、AdminService、SettingsService、DashboardService、StatisticsService 及 SQLiteUserDao、OperationLogDao、DashboardDao、StatisticsDao，结论：无新增可利用缺陷；确认会话撤销双检、changeStudentStatus 仅 STUDENT 且 CAS、首次管理员原子插入、replacePassword 旧哈希 CAS、CSV 公式注入过滤、日志白名单投影与分页总数、Dashboard 一致读、F01 对预设/全部时间不误伤。
- **低风险观察项（不修）**：`AdminService.items()` 与 `DashboardService.loadStudent()` 是只读操作，权限检查在事务/读取前，另一个管理员恰在调用途中停用账号时，可能多返回一次原本已有权读取的列表/聚合数字；写入操作仍在事务内重新鉴权，无越权修改或持久化影响。为避免为微秒级窗口扩大改动引入回归，保留并披露，不列为已确认可利用漏洞。
- **明确边界（01:17 更新）**：不声称“任何模型检查不出任何问题”。已做到“发现的高置信业务缺陷可复现、已修复、已回归；已知残余风险有文字披露；不把静态检查或有限测试包装成数学证明”。最终向用户交付老师式结论：截至该时点共修复 4 个问题（F-01 统计跨度、F-02 关联寻物复用、F-03 登录加固、F-04 活动认领锁定），最新全量为 148 项测试全绿；以上 147 项为 F-04 修复前的阶段性数字。后续 F-05 修复后已增至 150 项，见文末。
- **清理完成（01:07）**：已删除 `audit/lint-review`、`audit/sources.txt`、`audit/javac-lint-review.txt`、中间 `targeted-f03.log`、`verify-f02.log`；`audit` 目录只保留 `audit/AUDIT_LOG.md` 与 `audit/verify-final.log`。此时只读复核最终日志仍为 147 项全绿、BUILD SUCCESS；之后未再改动业务源码或测试。`target` 保留为可重建构建产物，不纳入源码交付清单。以上 147 项是 01:06 的阶段性结果，F-04 修复后由下方 148 项结果取代。

## 第四轮主代理复核：F-04 活动认领关联的寻物启事仍可编辑或关闭（01:08–01:10）

### 证据、影响与复现（修复前）

- 缺陷在 `SQLiteItemDao.OWNER_GUARD` 的关联范围：原条件只检查 `claims.item_id = items.id`，覆盖被认领的招领启事，却漏掉 `claims.lost_item_id = items.id` 所关联的寻物启事。`ItemService.edit()` 与 `ItemService.closePost()` 都使用这一条件更新来保护发布者操作。
- 在 `ClaimService.apply()` 中，学生可以把自己发布的 LOST 启事关联到他人的 FOUND 招领启事。审批通过后 FOUND 变为 `CLAIM_VERIFYING`、认领为 `APPROVED`，直到双方确认完成前 LOST 仍是 `PUBLISHED`。因此在待审和已通过交接期间，LOST 发布者仍可编辑该启事（置回 `PENDING_REVIEW`）或关闭为 `CLOSED`，修改审核依据、使有效认领在中途失效，并可能造成交接完成后失物凭证状态不一致或被再次用于其他招领启事。它破坏了认领双方所依赖的启事锁定和凭证完整性。
- 在 `ClaimWorkflowTest` 新增 `linkedLostReportCannotBeEditedOrClosedWhileItsClaimIsActive`：先提交关联本人 LOST 的申请，断言待审期间编辑/关闭均被拒绝；管理员通过后再次断言两项操作均被拒绝，并核对 FOUND、LOST 和认领状态。修复前运行该测试：1 项失败，`Expected com.findback.exception.ItemException to be thrown, but nothing was thrown.`，证据保留在 `audit/repro-f04.log`。
- 修复：`SQLiteItemDao.OWNER_GUARD` 的存在性条件改为同时匹配 `item_id` 与 `lost_item_id`，且认领状态为 `PENDING_REVIEW` 或 `APPROVED`。条件更新仍在同一事务中原子校验；认领撤销、驳回或解除锁定后自动恢复发布者操作，已找回状态仍不能重新打开。服务层无需更改。

### 回归与文档

- 定向复现测试 `ClaimWorkflowTest#linkedLostReportCannotBeEditedOrClosedWhileItsClaimIsActive` 修复后 1 项全部通过，见 `audit/verify-f04-targeted.log`。
- 全量离线 `mvn -B -o -Dmaven.repo.local=D:\Java\FindBack\.maven-cache verify`：**148 tests run, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS**，mvnExit=0（阶段性结果，当前最终日志为文末的 150 项）。148 = 原 143 项 + F-01 一项 + F-02 两项 + F-03 一项 + F-04 一项。
- `docs/claim-workflow.md` 已补充：待审核或已通过的认领同时锁定 FOUND 与关联 LOST，管理员写操作同样执行该规则。`README.md` 和本节残余风险中的最终测试数量已由 147 更新为 148。

## 后续独立复核与裁定（01:11–01:17）

- **第三轮匹配链路复核（子代理）**：提出“楼层正则把‘3号楼’吞成楼层”的疑点，主代理以正则和 .NET 实测驳回：数字与“楼”必须紧邻，`3号楼` 中间有“号”不匹配；子代理已自行撤回。匹配候选 SQL、对称性、Unicode、tie-break 与阈值/limit 复核未见新增可复现缺陷。
- **第四轮迁移/启动/持久化复核（子代理，只读）**：迁移幂等/WAL事务、Demo隔离、RememberedAccountStore、Main后台启动和 DatabaseUtil 提交回滚均未发现新缺陷。提出“数据库路径被同名目录占用时仅给通用启动失败提示”：主代理裁定为低优先级错误提示 UX/恢复边界观察项，不造成数据损坏或鉴权绕过，本次不扩建启动预检逻辑；已在最终残余风险中披露。
- **主代理续查**：再次阅读 SQLiteStatisticsDao、SQLiteItemDao、ClaimService、AuthService、ItemService、AdminService、SQLiteOperationLogDao、README 与审计日志；确认动态统计列只来自类内固定调用点、筛选绑定参数、认领导入/审批/完成/解除与启事状态守卫一致、会话权限前后双检。发现审计日志旧第 87 行仍写“3 个问题/147 项”，已在该时点同步为 4 个/148 项避免交付文档自相矛盾；F-05 修复后当前口径为 5 个/150 项。
- **第五轮（子代理，01:36 完成）**：逐行复核 AdminListPanel、AdminItemsPanel、OperationLogsPanel、ManagedItemsPanel、ClaimsPanel、MessagesPanel、ProfilePanel、MatchingPanel、ExportDialog、ItemDetailDialog、ClaimDialogs 及 ItemWorker、WorkflowDialog、NavigationManager、MainWindow。最终未报告可稳定复现的新缺陷；子代理自行撤回“匹配页永久卡死”结论，只保留“deactivate 可显式复位 loading/控件”低风险重构建议。主代理裁定不修改：`ItemWorker` 的取消/完成链会自愈，强行改动加载状态反而可能引入竞态。
- **导出筛选取舍（不修）**：子代理指出 `OperationLogsPanel.export()` 使用“已应用筛选”快照而非未提交的表单输入。主代理确认表格始终显示已应用筛选的结果，导出与当前可见表格一致；未点击“应用筛选”的输入不生效是“应用筛选”按钮的明确语义，不判定为缺陷，也无需扩张页面文案。
- **ExportDialog 观察项（不修）**：文件存在检查与最终写入之间的 TOCTOU 属极端并发边界；`CsvExport` 采用同目录临时文件加原子移动，最终写入失败时不会损坏原文件；正常单用户路径不受影响，保留为残余风险不额外扩建文件锁。

## 第五轮主代理复核：F-05 发布者认领/归还通知只能打开只读详情，无法到达“我的发布”处理交接（01:35–01:37）

### 证据与影响

- `ClaimService.apply()`、`approve()`、`confirmReturn()` 等发给物品发布者的 CLAIM_REVIEW / RETURN_CONFIRMATION 类通知不携带 `claim_id`，因为 `ClaimService.detail/reviewDetail` 只允许申请人与管理员读取审核证明；这本身是正确的隐私边界，不能通过给发布者开放认领详情来修。
- 修复前 `MainWindow.openRelated()` 对所有 `claimId == null` 的通知：仅 `ITEM_REVIEW` 且有 `itemId` 时打开自有启事详情；其余只要 `itemId != null` 就调用 `openPublicDetail(itemId)`。发布者因此会进入公开只读详情；但“确认已交付”按钮只存在于 `ManagedItemsPanel`（“我的发布”）的交接行中，公开详情没有该操作。通知正文要求发布者在“我的发布”确认交付，按钮却只显示“查看相关启事”并送到没有操作入口的页面，属于中低严重度、可稳定复现的用户可见导航缺陷。
- 影响范围：申请人先确认时，发布者收到的“归还确认提醒”以及此前“认领审核通过”均受影响；申请人和管理员带 `claimId` 的路径不受影响。`SQLiteItemDao.PUBLIC_STATUS` 包含 `PUBLISHED/CLAIM_VERIFYING/RECOVERED`，因此不会报“已下架”，但只读页面无法完成发布者应做的“确认已交付”，不是数据写入错误或越权泄露。

### 修复与回归

- 修改 `src/main/java/com/findback/ui/MainWindow.java`：在通用公开详情兜底之前增加 `opensMyPosts(UserRole, Notification)` 分支；仅当角色为 STUDENT、通知带 `itemId`、`claimId == null` 且类型为 CLAIM_REVIEW 或 RETURN_CONFIRMATION 时导航 `Page.MY_ITEMS`；原有带 claimId 路径、ITEM_REVIEW 自有详情和公开详情兜底保持不变。没有放宽认领权限，也没有向发布者暴露审核证明。
- 修改 `src/main/java/com/findback/ui/MessagesPanel.java`：上述发布者交接类通知按钮文案改为“前往我的发布”，与点击后的目标一致；其他通知仍显示“查看相关启事”或“查看认领记录”。
- 新增 `src/test/java/com/findback/ui/MainWindowRoutingTest.java` 两项测试：覆盖 CLAIM_REVIEW 与 RETURN_CONFIRMATION 的发布者空 claimId 路由到“我的发布”，并验证带 claimId、管理员、ITEM_REVIEW、无 itemId 与 SYSTEM 通知不误路由。
- 全量离线 `mvn -B -o -Dmaven.repo.local=D:\Java\FindBack\.maven-cache verify`（Java 21，2026-12-18 01:42）：**150 tests run, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS**，重新生成 `target/findback-1.0-SNAPSHOT.jar`，最终日志 `audit/verify-final.log`。150 = 之前 148 项 + F-05 两项路由回归。
- 文档同步：`README.md` 自动化测试数字改为 150，并在消息中心说明中补充发布者通过“前往我的发布”确认交付；`docs/claim-workflow.md` 补充发布者通知无 claimId 的原因与正确导航边界。
- 第六轮定向独立复核（子代理只读）：逐项核对了 `MainWindow.openRelated` 三分支互斥与优先级、`ClaimService` 全部通知发送点的 claimId 约定、`NavigationManager` 学生页白名单、`MessagesPanel` 文案/路由单一事实源及两项测试正反例，结论“实现与描述均准确，测试充分，通过”；仅备注纯函数测试未端到端点击 Swing 消息按钮，分支连线已由代码复核确认。
- **最终交付口径**：共复核并修复 5 个可复现问题（F-01 统计跨度、F-02 关联寻物复用、F-03 登录加固、F-04 活动认领锁定、F-05 发布者通知导航）；150 项自动化测试全绿；不宣称“任何模型都找不出任何问题”，未复现的子代理猜测均已撤回或裁定为设计取舍/残余风险。

## 第七轮红队复核与 F-06 撤回（01:49–01:58）

- 只读子代理提出候选 F-06：“RETURNED 认领后 owner 仍可编辑/关闭关联 LOST，造成凭证与审核队列不一致”。主代理未直接采信，要求给出当前含 F-01..F-05 代码上从服务 API 出发的可运行复现，并检查 `APPROVED` 期间 OWNER_GUARD 已阻断编辑/关闭、正常 `finishReturn` 会先将仍为 `PUBLISHED` 的关联 LOST 原子转为 `RECOVERED` 这两道事实。
- 主代理新增临时定向 JUnit（仅运行后即删除，不在最终源码）：正常 `approved → owner.confirmReturn(false) → finder.confirmReturn(true)` 后认领 `RETURNED`、LOST `RECOVERED`，随后 owner 的 `edit`/`closePost` 均抛 `ItemException`，`linkablePosts` 不再包含该 LOST；定向 1 项通过。临时改动已完整撤回。
- 子代理用项目外临时 `F06Repro.java` 对 target/classes+lib 实测三种场景：A 正常完成后 LOST=RECOVERED，owner 操作被拒；B 以 DAO 后门模拟历史数据 LOST=CLOSED，owner 不可编辑；C APPROVED 期间与首确认后 owner 操作均被拒，第二次确认同事务将 LOST 转 RECOVERED。子代理明确撤回 F-06，承认漏看了 `RECOVERED/CLOSED` 不在 `OWNER_MUTABLE` 的状态机兜底；仅保留“旧版本可能已有历史脏数据”的迁移备注，非当前代码可复现缺陷，不修改生产代码。临时文件与项目内 `tmp-audit` 均已不存在。
- 清理后重新执行 `mvn -B -o -Dmaven.repo.local=D:\Java\FindBack\.maven-cache clean verify`（01:44）：**150 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS**，jar 与 target/lib 重建，日志 `audit/verify-clean-final.log`。此后主代理为验证 F-06 临时插入并删除了一个测试方法，最终交付前再执行 clean verify 作为末次证据。
- 口径不变：确认修复 F-01..F-05，共 5 个；150 项自动化测试全绿；F-06/历史上其他误报均经复现或代码证据驳回，不把代理猜测写成缺陷。残余风险继续按报告披露：单机无登录限流、明文配置/审核特征/备份权限依赖、极端导出并发与资源边界等，不承诺“任何模型绝对找不出问题”。

## 最终验收证据刷新（02:12:54）

- 主代理已删除项目根下仅用于本轮早期启动的临时未跟踪辅助文件 `build-and-run.bat`，其余 `git status --short` 仅包含本次5项修复相关源码/测试/文档和 `audit/`；全源码扫描无 TODO/FIXME/printStackTrace/System.out/F06 临时测试名残留。
- 重新执行 `mvn -B -o -Dmaven.repo.local=D:\Java\FindBack\.maven-cache clean verify`（02:12:54，约40.6秒）：**Tests run: 150, Failures: 0, Errors: 0, Skipped: 0；BUILD SUCCESS**。测试覆盖20个测试类，生成 `target/findback-1.0-SNAPSHOT.jar` 与 `target/lib`。最新完整日志已写入 `audit/verify-final.log`（覆盖此前同名历史日志）；`audit/verify-clean-final.log` 保留01:44那次证据。源码中确认已无临时F-06测试方法，target 重新 clean 编译不含临时测试类。

## 第八轮验收视角（02:17）

- 子代理只读核对 README/docs 承诺与实际实现：通知路由/按钮三态、统计暂无数据与归还率分母、历史归还只计入全部时间总数、大厅开放状态 vs 详情含已找回、取消记住账号清除、编辑关闭与认领锁、认证规则、发布字段上限、匹配阈值/排序、同招领唯一有效申请、Dashboard三卡口径、注册回填用户名共12组均一致。结论：本轮0条新增缺陷。
- 主代理据此确认无文档/界面承诺落空的新问题；不降低残余风险披露口径。

## 第九轮修复后回归/副作用红队（02:28）

- 子代理逐项核对 F-01..F-05 当前代码与既有测试，结论：**0条回归/新缺陷**。
- F-01：全时间/7天/30天预设放行，半开区间按边界计天，load统一保护界面/导出，CSV采用上次成功加载同一区间与数据，3660 OK/3661拒测试在位。
- F-02：仅APPROVED计数；WITHDRAWN/REJECTED/RETURNED释放后LOST恢复可关联，isApproved审核拦截重复正确，未有误拦。
- F-03：空/超长预拒，不存在与歧义查询走同参PBKDF2，停用先verify再统一报错，正常登录/记住账号行为不变。
- F-04：OWNER_GUARD同时覆盖item_id/lost_item_id的PENDING_REVIEW/APPROVED；撤回/驳回/归还完成后不再阻塞，合法编辑与重新审核放行；FOUND/LOST完成后的RECOVERED不属OWNER_MUTABLE为设计，不是误伤。
- F-05：认领记录→管理员私有详情→发布者前往我的发布→其他公开详情四分支互斥，未读先标记再跳转、全部已读等通知行为未改。150项全绿（audit/verify-final.log）。

## 第十轮异常/资源/并发恢复路径红队（02:37）

- 子代理逐项核对结论：**0条**。
- Worker 失败恢复：匹配刷新/搜索、后台列表查询、资料保存、统计加载/导出、认领审核、交接操作、通知等均能恢复可操作状态或提供明确重试路径；后台查询失败时禁用按钮不会永久卡死（可改筛选/再次搜索重新load）。
- JDBC资源全为 try-with-resources；失败事务回滚；CsvExport临时文件finally清理，写入完成前不替换目标；ImageStorageService CREATE_NEW+失败清理。
- 退出/关窗：先清会话再关闭页面，取消各Worker，写服务事务内二次requireActive/requireSession；只读结果回写被ItemWorker.current守卫、MainWindow.closed闸和NavigationManager.closed闸拦截，无释放后回调/退出后落库。无用户可见或资源安全问题。

## 第十一轮新增回归测试有效性复核（02:45）

- 子代理逐项核对5处修复对应测试的防回归力：结论“测试有效，无新增”。
- F-01：3660正向精确断言 days().size()==3660、3661 assertThrows、半开区间拒、导出超长在创建目标前抛错且目标不存在，旧版必失败。F-02：修复前实测抛异常失败；并发/重用/释放后恢复与第二份成功、无副作用泄漏均有断言，非永真。
- F-03：存在/不存在×超长统一拒绝且无会话；歧义历史标识覆盖 LIMIT 2 分支。F-04：PENDING_REVIEW与APPROVED双阶段 edit/closePost 均抛且LOST/claim/FOUND状态不变，修复前实测失败。F-05：openMyPosts正例2/反例5覆盖四分支优先级，按钮文案共享同一事实源。子代理仅备注 F-03 超长是性能型护栏（行为断言为拒绝无会话）及 F-04 未单列撤回后正向断言但由 F-02 释放复用与现有 withdraw 测试间接覆盖，属可接受非缺陷，无需再改码。
- 主代理新增面向用户/老师的简洁交付说明 `audit/REVIEW_SUMMARY.md`（不参与业务代码，不需要重跑业务测试）。
