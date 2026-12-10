# FindBack Java 课程知识点与答辩源码

## 路径与方法

| 知识点 | 源码和关键方法 | 可讲解内容 |
| --- | --- | --- |
| 封装 | [User.java](../src/main/java/com/findback/model/User.java) 的私有字段和只读标识，[ProfileService.java](../src/main/java/com/findback/service/ProfileService.java) 的 `save` | 界面提交本人允许修改的字段，服务绑定会话和角色 |
| 继承、抽象类 | [Item.java](../src/main/java/com/findback/model/Item.java)、[LostItem.java](../src/main/java/com/findback/model/LostItem.java)、[FoundItem.java](../src/main/java/com/findback/model/FoundItem.java) 的 `getType` | 抽象基类保存共用字段，子类分别定义业务类型 |
| 多态、接口 | [MatchStrategy.java](../src/main/java/com/findback/service/MatchStrategy.java)、[WeightedMatchStrategy.java](../src/main/java/com/findback/service/WeightedMatchStrategy.java) 的 `score` 和 `hasRelevantContent` | 服务通过接口评分，页面不拼装算法或虚构分数 |
| 集合框架、排序 | [MatchService.java](../src/main/java/com/findback/service/MatchService.java) 的 `ORDER`、`match`，[WeightedMatchStrategy.java](../src/main/java/com/findback/service/WeightedMatchStrategy.java) 的 `similarity` | Set 的相邻码点集合、交集与并集，Comparator 的分数、日期和编号排序 |
| 异常处理 | [ItemException.java](../src/main/java/com/findback/exception/ItemException.java)、[DataAccessException.java](../src/main/java/com/findback/exception/DataAccessException.java)、[ItemWorker.java](../src/main/java/com/findback/ui/ItemWorker.java) 的 `done` | 对业务校验、数据库故障和文件错误提供合适反馈 |
| 文件 IO | [ImageStorageService.java](../src/main/java/com/findback/service/ImageStorageService.java) 的 `prepare`、`readStoredImage`，以及 [CsvExport.java](../src/main/java/com/findback/util/CsvExport.java) 的 `write`、`escape` | ImageIO 解码、相对受管路径、UTF-8 CSV 引号转义和公式防护 |
| 多线程 | [ItemWorker.java](../src/main/java/com/findback/ui/ItemWorker.java) 的 `start` 和 `cancel`，[AuthWindow.java](../src/main/java/com/findback/ui/AuthWindow.java) 的 `runWork` | 使用 SwingWorker 后台查库、计算和解码，在 EDT 更新当前组件 |
| Swing 与事件 | [NavigationManager.java](../src/main/java/com/findback/ui/NavigationManager.java) 的 `open`，[ItemPublishPanel.java](../src/main/java/com/findback/ui/ItemPublishPanel.java) 的 `edit` 和 `hasDraft` | CardLayout 页面切换、动作监听、窗口与草稿生命周期 |
| JDBC | [SQLiteItemDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteItemDao.java) 的 `searchPage` 和 `bindSearch` | PreparedStatement 参数绑定，LIMIT/OFFSET、try-with-resources 和结果投影 |
| 事务 | [DatabaseUtil.java](../src/main/java/com/findback/util/DatabaseUtil.java) 的 `inWriteTransaction`，[ClaimService.java](../src/main/java/com/findback/service/ClaimService.java) 的 `review`、`confirmReturn` 和 `finishReturn` | 同一连接处理状态、通知和日志，失败整体回滚。双方确认后再更新物品 |
| Java2D | [StatisticsCharts.java](../src/main/java/com/findback/ui/StatisticsCharts.java) 的 `Plot.paintComponent`、`Trend.draw` 和 `Donut.draw` | 抗锯齿绘制、量值坐标换算、圆弧裁切和悬停命中 |
| 安全凭据 | [PasswordUtil.java](../src/main/java/com/findback/util/PasswordUtil.java) 的 `hash`、`verify`，[ProfileService.java](../src/main/java/com/findback/service/ProfileService.java) 的 `changePassword` | 盐值与 PBKDF2，验证原密码，后台更新后清空输入数组 |

## 可直接讲解的小段源码

排序的主键为匹配分数，后续键解决同分结果波动。摘自 `MatchService`。

```java
Comparator.comparingDouble(MatchResult::score).reversed()
    .thenComparing(Comparator.comparing((MatchResult result) -> result.item().createdAt()).reversed())
    .thenComparing(Comparator.comparingLong((MatchResult result) -> result.item().id()).reversed());
```

只有第二方确认时才写入完成归还。摘自 `ClaimService.confirmReturn`。

```java
boolean bothConfirmed = applicant ? claim.getPublisherConfirmedAt() != null
        : claim.getApplicantConfirmedAt() != null;
if (bothConfirmed) {
    finishReturn(connection, account, claim, item, now);
}
```

失效的任务结果不再更新页面。摘自 `ItemWorker.done`。

```java
if (current != this) {
    return;
}
current = null;
```

## 四个真实问题

1. **智能匹配一度显示 0 条。** 只读排查发现，旧类别筛选排除了一条招领。保留候选的名称得 50 分，地点别名未被识别，得 0 分，综合 58.61，低于 70。加入名称包含、校园同义词、地点别名和相关性检查后，同一候选复算为 86.11，达到高度匹配。[第六阶段实测](stage-06-review.md#第六阶段补充验收)
2. **审批竞争和双方归还必须保持一致。** 第六阶段将检查和写入放在 IMMEDIATE 事务中，用原状态和条件更新避免两个请求同时通过。日志写入失败测试验证审批和关闭状态会一起回滚，第一方确认无法完成归还。[状态图和测试依据](claim-workflow.md)
3. **历史归还只有状态时无法准确分配日期。** 第七阶段从最后一次确认或明确的历史完成日志取得时间。只有已归还状态的旧记录用在累计总数，图表的日期分桶使用能确认日期的资料。[统计口径](statistics-design.md)
4. **发布草稿在返回和打开另一编辑记录时可能被覆盖。** 第八阶段把原始表单快照与当前输入比较，页面切换保留草稿，替换时要求确认，退出会话时销毁。增加了实际 Swing 窗口复验及 EDT 组件测试。[草稿与窗口设计](final-ui-design.md)

本项目各阶段使用了 AI 辅助阅读、设计、编码、调试、测试和文档整理。上述片段为项目现有源码摘录。答辩和个人贡献记录应由小组根据实际参与过程说明。
