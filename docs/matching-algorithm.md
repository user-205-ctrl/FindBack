# FindBack 智能匹配算法

## 候选范围

学生选择本人已公开且处于 `PUBLISHED` 状态的寻物或招领启事。候选必须是另一种类型，由另一位启用的学生发布，处于 `PUBLISHED`，且没有已通过或已归还的认领。查询使用公开字段投影。匹配只读取物品名称、类别、地点、事件日期和公开描述等公开字段。

拾取日期通常晚于或等于遗失日期。为容忍日期填写误差，允许拾取日早一天，扣减时间分并提示核对。以寻物为起点时，SQLite 查询拾取日期大于等于「遗失日减一天」的招领。以招领为起点时，查询遗失日期小于等于「拾取日加一天」的寻物。Java 使用 `LocalDate` 和 `ChronoUnit.DAYS.between(遗失日, 拾取日)` 对两种查询再次检查日期。

## 五项评分

| 维度 | 权重 | 评分规则 |
| --- | ---: | --- |
| 物品名称 | 30% | 非空名称相同或归一同义词后相同得 100 分。有意义的较短名称完整包含于较长名称时得 85 分。其余为 60% 字符二元组 Jaccard 与 40% 归一化编辑相似度。 |
| 类别 | 25% | 相同类别得 100 分，类别不同得 40 分，同时提高文字相关性要求。 |
| 地点 | 20% | 非空地点一致得 100 分，地点范围包含得 85 分，其余使用 Jaccard。两处均注明不同楼层时，地点分上限为 55。 |
| 时间 | 15% | 按拾取日与遗失日的天数差评分。 |
| 公开描述 | 10% | 字符二元组 Jaccard。 |

文本先执行 Unicode NFKC 和 `Locale.ROOT` 小写转换，再保留 Unicode 字母和数字。名称同义词目前包括「单车 → 自行车」「充电宝 → 移动电源」「饭卡 → 校园卡」「双肩包 → 背包」。单字符、纯数字和「物品」「东西」等泛称不触发名称包含加分。

地点别名包括「餐厅 → 食堂」「教学大楼 → 教学楼」和「图书大楼 → 图书馆」。例如「餐厅」与「食堂附近」得 85 分，「图书馆」与「图书馆三楼」得 85 分。「图书馆三楼」与「图书馆第 3 层」会归一为同一地点。「图书馆二楼」与「图书馆三楼」的不同楼层会降低分数。

二元组以 Unicode 码点分组，Jaccard 为 `100 × |A ∩ B| ÷ |A ∪ B|`。编辑相似度为 `100 × (1 − 最少编辑次数 ÷ 较长名称码点数)`，最少次数通过动态规划计算，允许插入、删除和替换。任一字段为空时对应文字相似度为 0；相同的非空单字符依然可以得 100 分。

| 日期差 | 拾取早 1 天 | 同一天 | 晚 1 天 | 晚 2–3 天 | 晚 4–7 天 | 晚 8–14 天 | 晚超过 14 天 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 时间分 | 55 | 100 | 90 | 75 | 50 | 20 | 0 |

## 相关性与推荐

- 同类别时，要求名称至少 45 分，或两条公开描述均至少 8 个有效字符且分别包含至少 5 个不同字符，描述相似度达到 65 分。
- 不同类别时，要求名称至少 85 分，或名称至少 50 分、描述至少 70 分且两条描述均满足上述长度及不同字符要求。
- 推荐阈值默认 60 分，高度匹配为 85 分，按综合分、发布时间、启事编号依次降序，最多展示 20 条。无结果时可临时用 50 分重新查询，相关性、日期与 SQL 资格限制始终生效。
- 高度匹配消息默认按 85 分及相同相关性规则生成。物品归属由管理员人工核实。

权重、别名、时间分和默认阈值集中在 [MatchConfig.java](../src/main/java/com/findback/config/MatchConfig.java)。从第七阶段起，管理员保存的普通及高度阈值从数据库读取，同步用于页面查询和推荐通知。[系统设置设计](admin-management-design.md#阈值设置)

## 评分示例

「蓝色钥匙」与「蓝色钥匙串」之前的名称二元组交集 3 项，合集 4 项，名称得 75 分。新版识别完整包含，名称得 85 分。若同属钥匙，「图书馆」与「图书馆二楼」有包含关系，拾取晚一天，公开描述相同，则新版综合分为 91.0，原版为 88.0。

```text
85 × 0.30 + 100 × 0.25 + 85 × 0.20 + 90 × 0.15 + 100 × 0.10 = 91.0
```

| 名称示例 | 原名称分 | 新名称分 |
| --- | ---: | ---: |
| 自行车 / 黑色捷安特自行车 | 28.6 | 85.0 |
| 自行车 / 单车 | 0.0 | 100.0 |
| 自行车 / 小羊玩偶 | 0.0 | 0.0 |

第六阶段对同一候选只读复算，综合分从 **58.61** 升到 **86.11**。候选计数和各项评分见 [第六阶段补充验收](stage-06-review.md#第六阶段补充验收)。

```mermaid
flowchart TD
    A["选择本人的已发布启事"] --> B["SQLite 按类型、状态、发布者和日期读取公开候选"]
    B --> C["以统一别名和楼层表达计算五项分数"]
    C --> D{"名称或描述达到相关性要求？"}
    D -- 是 --> E["按当前阈值筛选"]
    E --> F["按综合分、发布时间、启事编号降序"]
    F --> G["最多展示 20 条和五项评分明细"]
    D -- 否 --> H["排除该候选"]
```

```mermaid
classDiagram
    MatchStrategy <|.. WeightedMatchStrategy
    MatchService --> MatchStrategy
    MatchService --> ItemDao
    MatchService --> MatchResult
    MatchService --> MatchConfig
    WeightedMatchStrategy --> MatchConfig
    MatchingPanel --> MatchService
    ItemService --> MatchService
```

| Java 知识点 | 源码 |
| --- | --- |
| 接口与多态 | `MatchService` 通过 `MatchStrategy.score` 和 `hasRelevantContent` 调用具体策略。[MatchStrategy.java](../src/main/java/com/findback/service/MatchStrategy.java) |
| 集合与字符串 | 用 HashSet 计算二元组交集，Map 保存别名，动态规划两行滚动数组计算编辑距离。[WeightedMatchStrategy.java](../src/main/java/com/findback/service/WeightedMatchStrategy.java) |
| Comparator 与日期处理 | 按分数、发布时间及编号排序；使用 LocalDate 生成日期窗口，ChronoUnit 计算天差。[MatchService.java](../src/main/java/com/findback/service/MatchService.java) · [SQLiteItemDao.java](../src/main/java/com/findback/dao/sqlite/SQLiteItemDao.java) |
| SwingWorker 与事件监听 | 当前启事编号由选择器读取，后台查询结束后在 EDT 更新进度条和结果；取消失效任务避免刷新旧页面。[MatchingPanel.java](../src/main/java/com/findback/ui/MatchingPanel.java) · [ItemWorker.java](../src/main/java/com/findback/ui/ItemWorker.java) |
