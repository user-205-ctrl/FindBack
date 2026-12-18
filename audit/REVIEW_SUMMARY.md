# FindBack 第一版审查与交付摘要

> 审查对象：`D:\Java\FindBack`（Java 17 / Swing / SQLite / Maven）
> 最终代码验证：2026-12-18 02:12:54，`mvn clean verify` **BUILD SUCCESS**，**150 个测试，0 failures，0 errors，0 skipped**。
> 完整时间线、复现、撤回的误报与每轮证据见同目录 `AUDIT_LOG.md`；原始 `*.log` 按仓库 `.gitignore` 仅保留在本地，不在版本库中，按下文命令可重新生成。

## 一、结论

本轮多轮“审查 → 复现 → 修复 → 回归 → 换角度复审”确认并修复了 **5 个真实缺陷（F-01 ～ F-05）**，同时排除了若干诱人的但不可复现或实际被多层防护兜住的猜测（例如第 7 轮 F-06 已由子代理撤回）。

**不能诚实承诺“任何模型都绝对找不出问题”**。本次交付能保证的是：已知可复现缺陷已修复并有自动回归，构建和自动化测试通过，残余风险在下方明确披露。把“绝对完美”当作验收标准既不科学也不可测；但这份代码已经不是未经审查的第一版。

## 二、确认修复的 5 个问题

| 编号 | 严重度 | 问题 | 影响与复现要点 | 修复位置 |
|---|---|---|---|---|
| F-01 | 高（资源/可用性） | 管理员自定义统计区间没有跨度上限 | 选极大的起止日期（甚至极端年份）会生成海量逐日趋势点、拖死界面/OOM；这是正常管理员操作可触发的健壮性缺陷 | `StatisticsService.validateRange`：预设/全时间不受限；自定义区间必须有界且含首尾 ≤ **3660 天**；界面与 CSV 导出共用 `load()`；提示可读；`StatisticsServiceTest` 覆盖 3660 接受、3661 拒绝 |
| F-02 | 高（数据一致性） | 同一份“通过审核”的寻物启事可被重复用于多份招领认领 | 同一 LOST 能产出多个 APPROVED/RETURNED 认领凭证，破坏“一份寻物启事至多支撑一份有效认领”的规则 | 新增 `ClaimDao.hasApprovedClaimForLostItem`（仅 APPROVED 计数）；`ClaimService.linkablePosts` 排除已占用 LOST；`applyClaim` 关联时拒绝；`approveClaim` 审核时再次拒绝；写事务 `BEGIN IMMEDIATE` 内检查和写入；`ClaimWorkflowTest` 覆盖并发竞态与撤回/驳回/归还后的正常复用 |
| F-03 | 中（认证安全/健壮性） | 登录耗时侧信道 + 任意长密码进入 PBKDF2 | 未知账号提前返回，已存在/停用账号会做慢哈希，响应时间可区分账号是否存在；超长密码会被直接送入 600,000 次 PBKDF2，白耗 CPU/内存 | `AuthService.login`：先拒绝 >128 码点（注册规则相同）；未知账号也执行同参数一次 PBKDF2；停用账号先完成校验再统一报“账号或密码错误”；`AuthServiceTest` 覆盖超长输入、未知/停用/正常登录及记住账号流程回归 |
| F-04 | 高（并发一致性/业务规则） | 发布者可在认领审核期编辑/关闭被关联的寻物启事 | `OWNER_GUARD` 原先只检查 `item_id=items.id`，漏了 `lost_item_id=items.id`，因此 PENDING_REVIEW/APPROVED 的认领无法锁住关联寻物启事，可能改变审核依据或造成认领悬挂 | `SQLiteItemDao.OWNER_GUARD` 改为对 `(item_id=items.id OR lost_item_id=items.id)` 的 **PENDING_REVIEW、APPROVED** 一律阻断；撤回/驳回/归还完成不误伤合法编辑；`ClaimWorkflowTest` 覆盖审核期阻断、释放后恢复、终态不可改 |
| F-05 | 中（用户可见可用性） | 发布者从消息中心点“查看相关启事”只能到只读公开详情，无法完成“确认已交付” | 发给发布者的认领通知故意不带 claimId；原 `MainWindow.openRelated` 因无 claimId 落到公开详情。即使公告处于 CLAIM_VERIFYING/已找回可查看，公开详情也没有发布者专用的“确认已交付”按钮，正常流程在消息入口被截断 | `MainWindow.opensMyPosts` 判定 `STUDENT + claimId==null + itemId!=null + 类型 CLAIM_REVIEW/RETURN_CONFIRMATION` → 打开 `MY_ITEMS`（我的发布，可确认交付）；`MessagesPanel` 按钮改为“前往我的发布”；其他认领记录、管理员私有详情和普通推荐通知路由不变；新增 `MainWindowRoutingTest`（2项）正反例 |

每项的首发现轮次、失败复现与精确证据位置均记录在 `AUDIT_LOG.md`。

## 三、验证与质量门禁

- 最终一次干净构建（主代理执行，项目目录）：
  `mvn -B -o "-Dmaven.repo.local=D:\Java\FindBack\.maven-cache" clean verify` → **150 tests / 0 failures / 0 errors / 0 skipped，BUILD SUCCESS**，约 40.6 秒；本地原始日志为 `audit/verify-final.log`（被 `.gitignore` 忽略，未提交）。
- 测试类 20 个、150 项：Config 1 类 2 项；DAO/SQLite/Migration 4 类 16 项；Service 8 类 112 项（Auth 25、Claim 21、Dashboard 8、Image 6、Item 17、Management 14、Match 8、Statistics 6、WeightedMatch 7）；UI 5 类 12 项；Util 4 类 9 项。
- 变更后已重新编译打包：`target/findback-1.0-SNAPSHOT.jar` 与 `target/lib`。
- `git diff --check` 通过；源码无临时 F-06 测试方法、无 `tmp-audit` / `F06Repro` / TODO / FIXME / printStackTrace 等调试残留；临时根目录 `build-and-run.bat` 已删除。
- 实际图形界面冒烟：主代理启动过 `--demo` 窗口，完成首次管理员设置和登录，看到管理概览；确认标题为模拟数据版本、控制台无异常，测试完已退出 Java 进程。图形交互没有作为全流程自动化证据，结论以可重复的 Maven 测试与服务级复现为主。

## 四、不是缺陷/已撤回的猜测（避免误改）

- 第 7 轮 F-06：“RETURNED 后发布者仍可编辑 LOST”被主代理要求实测后撤回：正常完成时 `finishReturn` 同一事务已将 PUBLISHED 的 LOST 转 RECOVERED；APPROVED 期间 OWNER_GUARD 已阻断；RECOVERED/CLOSED 不在 OWNER_MUTABLE。子代理用项目外复现程序确认三场景均不可利用，临时测试/程序已删除，最终源码未包含。
- “号楼被当作楼层”的匹配误报：子代理声称正则会吞 `3号楼`，主代理用 .NET 正则对照实测该正则根本不匹配“号楼”（没有 `号` 分支），未据此改码。
- 发布者点通知进入公开详情的问题 F-05 已修；管理员点击认领通知进入私有审核详情、学生申请人进入我的认领、普通推荐通知进入公开详情均为预期。
- 许多“看起来可疑”的点（日期过滤分散在 SQL/Java 两层、统计区间半开、记录状态顺序等）已由子代理逐项验证为最终结果一致或合理设计，未为迎合猜测而制造改动。

## 五、残余风险与诚实边界（不声称绝对无缺陷）

1. **认证滥用**：本地离线桌面系统没有登录限流/失败锁定；`AuthService` 已均衡账号枚举时延并拒绝超长密码，但能访问本机数据文件的人仍可离线猜密码。PBKDF2 600k 迭代只能减缓。
2. **本机文件/权限边界**：SQLite 数据库、CSV 导出、备份、`remembered-account` 标识文件和上传图片依赖操作系统账户/目录权限；Windows 共享账户或恶意本机管理员不在应用可防御范围。
3. **资源极端量**：自定义统计已限 3660 天，但海量数据（数十万条启事/日志/用户）的大范围统计、CSV 导出仍可能受内存/磁盘速度限制；导出是本地同步写入且失败会清理临时文件。
4. **UI/环境**：只做了有针对性的人工冒烟和现有 Swing 测试，未覆盖所有 Windows 缩放、输入法、外观主题或真实人工交互组合；截图/像素级外观不属于本次功能正确性验证目标。
5. **测试与审查边界**：自动化测试 150 个，覆盖核心业务/权限/状态机/DAO/日期/路由/导出等；测试通过不等于形式化证明。本报告不保证“任何未来修改或任意模型都找不到任何问题”。

## 六、如何复验

```powershell
Set-Location D:\Java\FindBack
& 'D:\Java\tools\apache-maven-3.9.9\bin\mvn.cmd' -B -o '-Dmaven.repo.local=D:\Java\FindBack\.maven-cache' clean verify
```

预期末尾：`Tests run: 150, Failures: 0, Errors: 0, Skipped: 0` 与 `BUILD SUCCESS`。

若在别的机器没有本地 `.maven-cache`：先连网执行 `mvn clean verify` 让 Maven 下载依赖即可。图形启动可用 `run.bat --demo`（隔离模拟数据）或按 README 正常启动。

## 七、交付文件

- 生产修复：`src/main/java` 下 8 个文件（AuthService、StatisticsService、ClaimService、ClaimDao、SQLiteClaimDao、SQLiteItemDao、MainWindow、MessagesPanel）。
- 新增/扩展测试：`AuthServiceTest`、`ClaimWorkflowTest`、`StatisticsServiceTest`，新增 `src/test/java/com/findback/ui/MainWindowRoutingTest.java`。
- 文档同步：`README.md`、`docs/authentication-design.md`、`docs/claim-workflow.md`。
- 纳入版本库的审计文档：`audit/AUDIT_LOG.md`、`audit/REVIEW_SUMMARY.md`。本地原始日志 `verify-final.log`、`verify-clean-final.log`、`verify-f04-targeted.log`、`repro-f04.log` 按仓库 `.gitignore` 保留在工作目录但未提交，可由复验命令重新生成。
