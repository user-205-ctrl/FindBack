# FindBack 第五阶段开发与验收记录

日期为 2026 年 12 月 3 日，以下时间为北京时间。

第五阶段完成了寻物和招领发布、图片存储、失物大厅、筛选分页、公开详情、本人发布管理及基础管理员审核。桌面端已验证「学生发布、管理员审核、其他学生搜索并查看详情」的完整流程。

## 文件变更

| 范围 | 新增 |
| --- | --- |
| `model` | `ItemDraft.java`、`ItemPage.java`、`ItemRecord.java` |
| `exception` | `ItemException.java` |
| `service` | `ItemService.java`、`ImageStorageService.java` |
| `ui` | `ItemPublishPanel.java`、`LostFoundHallPanel.java`、`ManagedItemsPanel.java`、`ItemDetailDialog.java`、`ItemGrid.java`、`ItemPhoto.java`、`ItemUi.java`、`ItemWorker.java` |
| 测试 | `ItemServiceTest.java`、`ImageStorageServiceTest.java`、`ItemMigrationTest.java` |
| 文档 | `item-management-design.md`、`stage-05-review.md` |

修改 `README.md`、`Main.java`、`ItemDao.java`、`OperationLogDao.java`、`SQLiteItemDao.java`、`SQLiteOperationLogDao.java`、`DatabaseInitializer.java`、`AuthWindow.java`、`MainWindow.java`、`DashboardPanel.java`、`ItemCard.java`。原 `ThumbnailLoader.java` 的职责并入共享的图片服务和网格。现有 `.gitignore` 的 `/data/` 规则覆盖正式图片目录。

## 业务与数据

- **发布**。会话确定发布者，服务校验字段及事件日期并创建待审核启事。发布者与提交 UUID 建立唯一索引，防止同一次提交写入两条记录。
- **审核与本人管理**。管理员只可处理当前仍待审核且版本匹配的记录。审核状态、原因和操作日志在同一事务提交。发布者可查看驳回原因、修改重提或确认关闭，归属、状态和版本均由服务层及条件更新保护。
- **公开大厅**。只查询未完成的公开启事，复用公开字段投影。关键词、地点、类型、类别和日期通过 PreparedStatement 绑定，排序由枚举生成，每页 12 项。详情只展示公开字段与昵称。首页和大厅共用物品卡片。
- **图像与首页联动**。后台校验 JPG、JPEG、PNG 的实际格式、5 MB 和像素限制，按比例保存 UUID 命名的图片副本。发布失败会清理本次无引用的新文件，编辑时保留原图片。审核、重提及关闭后，首页或列表可重新查询当前数据。

正式数据库启动时会增量迁移到版本 1，仅向 `items` 添加 `rejection_reason`、`revision` 和 `submission_token`，并创建提交唯一索引。旧库迁移与重复启动均有测试覆盖。开发过程中正式库文件的 SHA-256 前后一致，GUI 验收使用项目 `target/` 下的数据库及图片目录。

## Java 课程知识点

| 知识点 | 位置 |
| --- | --- |
| 封装、继承、多态、枚举及业务校验 | `ItemService` 构造 `LostItem` 或 `FoundItem`，集中控制发布者、状态和权限。[ItemService.java](../src/main/java/com/findback/service/ItemService.java) |
| List、ArrayList、JDBC 和 PreparedStatement | `SQLiteItemDao` 组合条件并绑定参数，控制排序、分页和带版本的写入。[SQLiteItemDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteItemDao.java) |
| JDBC 事务和异常处理 | 审核更新和日志共享连接，写入失败时一起回滚。建库使用版本迁移。[ItemService.java](../src/main/java/com/findback/service/ItemService.java) · [DatabaseInitializer.java](../src/main/java/com/findback/util/DatabaseInitializer.java) |
| 文件 IO、ImageIO 与 Swing 绘图 | 验证尺寸、抽样解码、归一保存及等比例预览。[ImageStorageService.java](../src/main/java/com/findback/service/ImageStorageService.java) |
| 事件监听、SwingWorker 与线程切换 | 表单、筛选和审核通过事件监听发起后台任务。工作槽取消过期任务并在 EDT 更新界面。[ItemPublishPanel.java](../src/main/java/com/findback/ui/ItemPublishPanel.java) · [ItemWorker.java](../src/main/java/com/findback/ui/ItemWorker.java) |

流程图、类图及具体状态规则见 [物品管理设计](item-management-design.md)。

## 实际编译和测试

使用 JDK 21.0.7、IDEA 内置 Maven 3.9.16 和项目缓存离线运行 `verify`。最终构建于 **16:32:38** 完成，主源码 80 个、测试源码 12 个，以 Java 17 为编译目标，结果为 **BUILD SUCCESS**。

| 测试范围 | 总数 | 通过 | 失败 | 错误 | 跳过 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 前四阶段回归 | 58 | 58 | 0 | 0 | 0 |
| 物品业务 | 17 | 17 | 0 | 0 | 0 |
| 图片存储 | 5 | 5 | 0 | 0 | 0 |
| 旧库迁移 | 1 | 1 | 0 | 0 | 0 |
| **合计** | **81** | **81** | **0** | **0** | **0** |

新增测试验证两类发布、必填字段及未来日期、图片格式和尺寸、落盘和读取、待审核隔离、通过和驳回、修改重提、组合筛选、排序分页、归属和终态限制、关闭、管理员权限、隐私投影、并发提交去重和审核日志回滚。

## Windows 桌面验证

在 150% 缩放下，以三个临时账号运行实际 Swing 窗口。验证了无效日期提示、最小窗口双栏和图片预览、文件选择器导入、原文件移除后读取副本、两类启事发布、通过和驳回、本人看到原因并重提、其他学生搜索、公开详情、关闭确认及关闭后大厅和首页统计变化。截图中的启事、图片和验证文字均为临时测试数据。

## 遇到的问题与处理

| 发现 | 处理与验证 |
| --- | --- |
| 旧物品表没有驳回原因和并发版本，原状态更新方法不足以处理重复审核 | 使用增量迁移和版本条件更新。旧行保留测试、过期审核测试及重复审核测试通过 |
| 照片和数据库属于不同的存储资源，写入失败可能产生无引用图片 | 先保存新副本，数据库操作失败后检查引用再清理。本次失败图片清理和旧图保留测试通过 |
| 原缩略图从项目路径读取，替换数据库时图片目录没有随库隔离 | 统一由 `ImageStorageService` 解析受管路径，复用首页和大厅加载规则。桌面流程删除了选择的原图，显示仍正常 |

## 人工验收事项

小组可在不同 Windows 缩放和字体设置下复核文件选择器、键盘连续操作、长文字滚动、各类真实相片预览及多页大厅的滚动体验。正式数据库首次启动会执行版本迁移。认领申请、智能匹配、完整认领审核和其他高级管理功能仍按后续阶段安排。
