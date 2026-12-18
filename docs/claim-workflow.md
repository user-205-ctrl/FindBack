# FindBack 认领、核实和交接

## 操作权限

- 已登录且状态正常的学生只能申请他人已发布的招领启事，证明需填写认领理由及可核实的独有特征，最多 1000 字。可关联本人已发布的寻物启事。对同一招领启事，每位学生只能有一份有效申请，其他学生可以分别提交待审核申请。同一份寻物启事至多支撑一份已通过审核且尚未解除或完成的认领：已有这样的关联认领时，不能再用这份寻物启事申请其他招领物品；同时存在的多份待审核申请也至多一份可通过。管理员解除交接锁定后原申请变为驳回，这份寻物启事才能重新关联。只要一份招领启事或它关联的寻物启事上存在待审核或已通过的有效认领，发布者就不能编辑或关闭对应启事，须等该认领被撤销、驳回、解除锁定或完成交接；管理员在写事务内同样执行这一锁定规则。
- 申请人可查看自己的认领记录及证明，可撤销本人待审核申请。驳回或撤销后的申请保留在历史中，满足条件时可重新提交。
- 启用的管理员可按状态查看审核队列，并比较招领信息、隐藏特征、认领证明和关联寻物信息。通过和驳回都记录审核意见。通过前须在审核对话框确认已完成人工核实。
- 对两侧的交接确认，服务层从会话和记录判断申请人或发布者身份。发布者从「我的发布」看到两侧确认状态。该入口只读交接编号及确认时间。
- 消息由当前账号的编号限定读写范围。消息链接进入认领或启事页面后，目标服务再次校验权限。为保护审核证明，发给发布者的认领审核及归还确认类通知不携带认领编号，消息按钮显示「前往我的发布」，点击后直接进入发布者可以查看交接状态并完成「确认已交付」的页面，而不是只读的公开详情；申请人和管理员的通知仍进入对应认领记录。

新建或编辑招领启事时要求填写隐藏特征。服务拒绝空白、纯标点及「暂无」等占位文字。管理员可通过刻字、磨损位置或内袋物品核验，历史记录缺少有意义的隐藏特征时，会在对照面板提示查看其他有效证明。核验只需要足以辨认物品的特征。公开详情、匹配投影与消息正文都只使用允许公开的字段或固定提示。

## 状态规则

```mermaid
stateDiagram-v2
    [*] --> PENDING_REVIEW : 学生提交
    PENDING_REVIEW --> WITHDRAWN : 申请人撤销
    PENDING_REVIEW --> REJECTED : 驳回或竞争申请通过
    PENDING_REVIEW --> APPROVED : 人工核实通过并锁定招领启事
    APPROVED --> APPROVED : 一方确认，继续等待交接
    APPROVED --> RETURNED : 第二方确认
    APPROVED --> REJECTED : 管理员记录理由并解除锁定
    RETURNED --> [*]
    WITHDRAWN --> [*]
    REJECTED --> [*]
```

| 操作 | 招领启事 | 关联寻物启事 |
| --- | --- | --- |
| 提交、撤销或驳回 | 保留已发布状态 | 保持当前状态 |
| 通过 | 已发布 → 认领核实中 | 保持当前状态 |
| 单方确认 | 认领核实中 | 保持当前状态 |
| 双方确认 | 认领核实中 → 已找回 | 若仍归申请人且已发布，同步标记已找回 |
| 解除锁定 | 认领核实中 → 已发布 | 保持当前状态 |

审核通过时，其余待审核的竞争申请在同一事务驳回，记录原因并通知相关用户。审核及重新申请还会检查关联寻物启事是否已被另一份有效的已通过认领占用，防止一份失物证明同时用于多件招领物品；发回重新申请或解除交接锁定后即可再次使用。解除交接锁定将原申请记录为驳回，审核意见记录解除原因。原记录继续保留已登记的单方确认，重新申请会产生新的记录和确认时间。统计按存在已归还申请的招领物品去重，关联寻物启事不会计为第二次归还。

```mermaid
flowchart TD
    A["学生在招领详情提交理由与独有特征"] --> B["管理员查看证据对照"]
    B --> C{"人工审核"}
    C -- 驳回 --> E["保存意见并通知申请人"]
    C -- 通过 --> F["锁定物品并驳回其他待审核申请"]
    F --> G["线下交接"]
    G --> H{"双方都已确认？"}
    H -- 一方已确认 --> I["提醒另一方"]
    I --> H
    H -- 是 --> J["更新申请与物品并通知双方"]
    G -- 交接失败 --> K["管理员登记理由并解除锁定"]
```

## SQLite 与事务

启动时从版本 1 增量迁移至 2。两列可空确认时间加入 `claims`。通知表加入可空的 `item_id`、`claim_id` 和 `match_key`，历史消息仍保留其已读状态，历史认领不补写确认时间。匹配键由启事编号的较小值和较大值组成，在同一用户范围内唯一。同一组合再次通过信息审核时，消息插入通过唯一索引去重。

`DatabaseUtil.inWriteTransaction` 使用 SQLite 的 IMMEDIATE 模式，在读取业务条件前取得写事务。后开始的写事务等待前一个事务结束，再重新读取状态。服务检查有效申请和成功认领记录，DAO 的条件更新进一步要求原状态一致，并且每个确认字段仍为空。这样，重复点击、并发提交和并发审批都会经过相同的数据库校验。

审批通过、竞争申请驳回、物品状态、通知、日志使用同一 JDBC 连接。第二方确认、双方状态、招领与仍有效的关联寻物、通知及日志也在同一事务提交。任何一步失败会整体回滚。首次确认和对应提醒同样一起保存。页面依据提交后的记录刷新。

```mermaid
classDiagram
    Item <|-- FoundItem
    Item <|-- LostItem
    ClaimDao <|.. SQLiteClaimDao
    NotificationDao <|.. SQLiteNotificationDao
    ClaimService --> AuthService
    ClaimService --> ClaimDao
    ClaimService --> ItemDao
    ClaimService --> OperationLogDao
    ClaimService --> DatabaseUtil
    ClaimService --> NotificationService
    NotificationService --> NotificationDao
    ClaimsPanel --> ClaimService
    ManagedItemsPanel --> ClaimService
    MessagesPanel --> NotificationService
```

| 知识点 | 源码 |
| --- | --- |
| 抽象类、继承与多态 | `Item` 定义物品的共用字段，`LostItem` 和 `FoundItem` 实现类型行为；`SQLiteItemDao.readItem` 将保存的类型还原为子类。[Item.java](../src/main/java/com/findback/model/Item.java) · [SQLiteItemDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteItemDao.java) |
| DAO 接口和 PreparedStatement | `ClaimDao` 声明操作，`SQLiteClaimDao` 绑定参数，`transition`、`confirm` 检查原状态及确认字段。[ClaimDao.java](../src/main/java/com/findback/dao/ClaimDao.java) · [SQLiteClaimDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteClaimDao.java) |
| JDBC 事务、异常处理 | `ClaimService` 抛出校验异常，`DatabaseUtil` 提交或回滚，`DataAccessException` 留存原始数据库异常。[ClaimService.java](../src/main/java/com/findback/service/ClaimService.java) · [DatabaseUtil.java](../src/main/java/com/findback/util/DatabaseUtil.java) |
| GUI 事件监听、SwingWorker | 表单提交、审核、确认和消息操作通过监听器触发，工作槽取消失效查询并在 EDT 渲染结果。[ClaimDialogs.java](../src/main/java/com/findback/ui/ClaimDialogs.java) · [ClaimsPanel.java](../src/main/java/com/findback/ui/ClaimsPanel.java) · [ItemWorker.java](../src/main/java/com/findback/ui/ItemWorker.java) |
