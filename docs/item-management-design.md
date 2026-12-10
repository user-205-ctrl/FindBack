# FindBack 物品管理设计

## 发布与审核

寻物和招领共用 `ItemPublishPanel`，按 `ItemType` 调整标题、地点、日期标签及隐私提示。`ItemDraft` 只包含表单字段，由 `ItemService` 从会话确定发布者并构造 `LostItem` 或 `FoundItem`。

名称、地点、公开描述和隐藏验证特征必填，上限分别为 60、100、1000、500 字。类别必选，事件日期须在 1900 年至当天之间。发布时状态为 `PENDING_REVIEW`。提交期间禁用控件，SQLite 通过发布者与 UUID 提交标识去重。同一次请求重试返回已保存编号。

管理员从队列打开内部详情，再提交通过或驳回。驳回须填写 1–300 字原因。审核以当前待审核状态和版本为条件，并在同一条 SQL 中校验管理员仍启用。更新与 `operation_logs` 中的操作记录同一事务提交。

```mermaid
flowchart TD
    A["学生填写寻物或招领表单"] --> B["校验身份、表单和可选图片"]
    B --> C["带提交标识写入待审核启事"]
    C --> D["管理员查看内部详情"]
    D --> E{"启事当前仍待审核且版本一致？"}
    E -- "否" --> F["提示刷新"]
    E -- "通过" --> G["公开启事并保存审核日志"]
    E -- "驳回" --> H["保存驳回原因及审核日志"]
    H --> I["发布者修改并重新提交"]
    I --> C
    G --> J["其他学生组合筛选并查看公开详情"]
```

## 状态与兼容

| 操作 | 允许的原状态 | 后续状态 |
| --- | --- | --- |
| 新发布 | 无 | `PENDING_REVIEW` |
| 管理员通过 | `PENDING_REVIEW` | `PUBLISHED` |
| 管理员驳回 | `PENDING_REVIEW` | `REJECTED` |
| 本人保存编辑 | `PENDING_REVIEW`、`PUBLISHED`、`REJECTED` | `PENDING_REVIEW`，清除上次驳回原因 |
| 本人确认关闭 | `PENDING_REVIEW`、`PUBLISHED`、`REJECTED` | `CLOSED` |

本人编辑和关闭都在服务层检查归属、状态和版本。数据库更新还检查当前是否存在待审核或审核通过的认领申请。认领核实中和已找回的启事无法执行这两项操作。关闭只更新状态，保留记录与关联关系。

启动时 `DatabaseInitializer` 把 SQLite 旧库从 `PRAGMA user_version = 0` 升到版本 1。为 `items` 增加可空的 `rejection_reason`、默认 0 的 `revision`、可空的 `submission_token`，并建立发布者与提交标识的组合唯一索引。迁移与版本更新在同一事务内完成，旧行与外键保留。

## 图片

`JFileChooser` 选择图片后，在后台读取和验证实际格式。接受 JPG、JPEG、PNG，原始文件最多 5 MB，最长边 6000 像素，总像素不超过 2000 万。ImageIO 先检查尺寸，再抽样解码，按比例生成预览及最长边不超过 1100 像素的副本。

默认保存到 `data/images/`，数据库存储形如 `images/<UUID>.png` 的相对路径。替代数据库使用该库所在目录。读取限定受管目录、规范文件名及常规文件，拒绝绝对路径、目录遍历和符号链接目标。移走原始文件后，启事仍能读取保存的副本。

提交失败时，先检查数据库引用，再清理本次无引用的新图片。更换或移除图片时保留旧文件，避免破坏已有引用。缺失、损坏或非受管的旧路径由界面显示分类占位图。

## 筛选和展示

大厅可组合类型、名称或描述关键词、类别、地点和日期区间。查询使用 `PreparedStatement` 绑定用户值，排序仅从 `ItemPage.Order` 选择发布时间和编号的正序或倒序。默认每页 12 条，多查询一条用来判断是否还有下一页。

大厅读取已发布和认领核实中两种未完成的公开状态。首页继续沿用已有的公开状态及统计定义。两处共用 `ItemGrid` 和 `ItemCard`，卡片提供详情入口，图片按统一比例布局。

公开详情返回 `ItemSummary` 与发布者的公开昵称。本人详情和管理员待审核详情分别经过权限检查后，才能读取隐藏验证特征与驳回原因。首页、我的发布和审核队列进入页面时重新读取，顶部刷新按钮也会触发查询。

```mermaid
classDiagram
    Item <|-- LostItem
    Item <|-- FoundItem
    ItemDao <|.. SQLiteItemDao
    ItemService --> ItemDao
    ItemService --> OperationLogDao
    ItemService --> ImageStorageService
    ItemPublishPanel --> ItemService
    LostFoundHallPanel --> ItemService
    LostFoundHallPanel --> ItemGrid
    ManagedItemsPanel --> ItemDetailDialog
    ManagedItemsPanel --> ItemService
```

## 核心类和课程知识点

| 类及方法 | 对应实现 |
| --- | --- |
| `ItemService.publish`、`edit`、`closePost`、`review` | 封装校验和权限，按类型构造实体，使用枚举控制状态，统一抛出业务异常。[ItemService.java](../src/main/java/com/findback/service/ItemService.java) |
| `SQLiteItemDao.searchOpen`、`reviewPending` | 用 List、ArrayList 收集结果与查询条件，通过 PreparedStatement 绑定值，按状态和版本保护并发写入。[SQLiteItemDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteItemDao.java) |
| `ImageStorageService.prepare`、`save`、`thumbnail` | 文件 IO、ImageIO、抽样解码和等比例绘图。[ImageStorageService.java](../src/main/java/com/findback/service/ImageStorageService.java) |
| `ItemPublishPanel`、`LostFoundHallPanel`、`ManagedItemsPanel` | Swing 事件监听分别处理提交、筛选分页和个人管理。[ItemPublishPanel.java](../src/main/java/com/findback/ui/ItemPublishPanel.java) · [LostFoundHallPanel.java](../src/main/java/com/findback/ui/LostFoundHallPanel.java) |
| `ItemWorker` | 使用 SwingWorker 调度 IO 和数据库操作，并在 EDT 提交界面结果。[ItemWorker.java](../src/main/java/com/findback/ui/ItemWorker.java) |
