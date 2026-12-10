# FindBack 数据统计与可视化设计

统计查询由 SwingWorker 调用 `StatisticsService`。权限通过后，`SQLiteStatisticsDao.read` 在同一读取事务中获取指标、趋势和分布。页面支持近七天、近三十天、全部时间及自定义起止日期。两个日期都包含在筛选区间中。

## 统计口径

| 指标 | 时间维度和规则 |
| --- | --- |
| 寻物、招领 | 按启事 `created_at`，分别计数 `LOST` 与 `FOUND`，包含所有状态 |
| 待审核信息、待处理认领 | 按启事或认领的创建时间筛选，状态为当前的 `PENDING_REVIEW` |
| 用户数 | 按账号注册时间计算，包含学生及管理员 |
| 实际归还 | 以 `RETURNED` 认领对应的招领启事编号去重。时间取双方最后确认时点 |
| 招领归还率 | 选定发布期间内当前为已发布、认领核实中或已找回的招领作分母。其中已经实际归还的招领作分子，即使归还发生在发布区间之后也计入 |
| 类别、物品状态 | 对同一发布期间内的启事按类别或当前状态分组 |
| 遗失地点 | 同一发布期间内的寻物启事，去除首尾空白后按地点文本分组，显示前十。地点别名保留各自原文，便于区分同名楼栋或楼层 |

事件日期表示实际拾取或遗失发生的日期，物品管理用它筛选。统计关注发布行为，使用启事发布时间。完成归还的时间取两方确认时间中较晚的一项。若历史记录缺少双方确认时间，但已有明确的完成归还日志，则读取该日志时间。仅有 `RETURNED` 状态且时间未知的旧记录可计入全部时间总数，按日或指定区间的归还统计只计有时间证据的记录。同一招领有多个历史归还申请时，按物品计一次，趋势使用最早可证实的归还日期。与首页一致，处于待审核或已驳回的异常历史招领从归还统计排除。关联寻物的找回状态不会计为第二次归还。

查询返回日期、寻物发布数、招领发布数及实际归还数。自定义区间补齐两端及中间无数据日期，全部时间趋势从最早到最晚有记录日期补齐。没有有效招领时归还率显示「暂无数据」。

## Java2D 绘图

`StatisticsCharts` 用同一 Plot 基类开启形状和文字抗锯齿，按当前宽高绘制。折线图依据三个系列的最大值生成 Y 轴刻度及点位，单日点居中，鼠标横坐标映射至具体日期。环形图以类别占比决定圆弧角度，用 `Area.subtract` 裁去圆心，扇区作为悬停区域。横向柱状图用最大值缩放矩形，地点标签过长时使用省略号并在悬停显示原文和数量。空数据和全零区间分别展示明确文本，坐标缩放使用正数分母。颜色沿用主题的青绿、深蓝，并搭配可区分的辅助色。

```mermaid
flowchart LR
    A[日期筛选与刷新] --> B[SwingWorker]
    B --> C[StatisticsService 权限检查]
    C --> D[SQLite 查询与聚合]
    D --> E[补齐无数据日]
    E --> F[Java2D 图表与指标]
    D --> G[标准 Java IO 导出 CSV]
```

## CSV

导出通过文件选择器获得路径，现有文件由用户确认是否覆盖。后台再次校验管理员权限，并按照当前已加载的日期条件重新查询。统计 CSV 包含汇总、日趋势、类别、地点和状态分布。日志 CSV 只包含管理员界面可见的时间、操作者、类型、对象和安全摘要。

文件采用带 BOM 的 UTF-8，由 `BufferedWriter` 输出。字段使用双引号包裹，字段内双引号加倍，保留逗号和换行。默认保护以 `=`、`+`、`-` 或 `@` 等开头的用户文本，添加前导单引号，数字值仍按数字输出。文件全部写完后才移动到目标位置。导出界面显示实际保存路径。

## Java 课程知识点

- SQLite CTE、JOIN、GROUP BY、日期和去重归并。[SQLiteStatisticsDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteStatisticsDao.java)
- Java record、LocalDate、可选归还率与不可变快照。[StatisticsData.java](../src/main/java/com/findback/model/StatisticsData.java) · [DateRange.java](../src/main/java/com/findback/model/DateRange.java)
- Java2D、抗锯齿、事件命中测试和组件缩放。[StatisticsCharts.java](../src/main/java/com/findback/ui/StatisticsCharts.java)
- SwingWorker、筛选事件与文件选择器。[StatisticsPanel.java](../src/main/java/com/findback/ui/StatisticsPanel.java) · [ExportDialog.java](../src/main/java/com/findback/ui/ExportDialog.java)
- UTF-8、转义、try-with-resources 和文件覆盖控制。[CsvExport.java](../src/main/java/com/findback/util/CsvExport.java)
