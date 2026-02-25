# ColuTable 新人入门指南

> 目标：帮助你在 1~2 周内读懂代码、跑通测试、开始提交有效改动。

## 1. 项目是什么

ColuTable 是一个基于 Java 的内存列式表引擎，提供：
- 列式存储与位图（行有效位/空值位）
- 关系型计算能力（groupBy、join、window）
- 可选索引能力（前缀索引、范围索引、Bloom 快速拒绝）
- 序列化导入导出能力（Arrow/CSV，Parquet 目前占位）

---

## 2. 目录导览（先建立地图）

```text
src/main/java/jl/table
  HyperColuTable.java      // 核心表对象：读写、并发、compact、窗口入口
  ColumnFamily.java        // 列与元信息管理：列名索引、类型、null bitmap、Bloom
  TableSnapshot.java       // 查询快照视图（读路径核心）
  QueryEngine.java         // groupBy/join/window 计算引擎
  Serializer.java          // Arrow/CSV/Parquet（部分占位）
  ColuCore.java            // 常量定义：类型、聚合、窗口、join

src/main/java/jl/table/column
  ChunkedColumn.java       // 分块列抽象
  StringColumn.java        // 字典编码 + 可压缩字符串列
  RLEIntColumn.java        // RLE 压缩整型列
  ...

src/main/java/jl/table/indexable
  IndexableColuTable.java  // 含索引能力的表
  IndexManager.java        // 索引创建/重建/异步更新
  Index.java               // TreeMap + BitSet 索引结构
  IndexableQueryEngine.java// where/range/selectAs

src/test/java
  jl/table/...             // 核心与查询测试
  jl/table/indexable/...   // 索引测试
```

---

## 3. 建议先读的 6 个文件（按顺序）

1. `HyperColuTable.java`
   - 先看 `insertRow/getCell/setCell/compact`。
   - 理解并发：`StampedLock` + 分列锁。
2. `ColumnFamily.java`
   - 看 null bitmap 与 Bloom 的更新逻辑。
3. `TableSnapshot.java`
   - 看读路径为什么优先走 snapshot。
4. `QueryEngine.java`
   - 看 groupBy/join/window 三条主线。
5. `IndexableColuTable.java`
   - 看“有索引表”如何扩展核心表。
6. `IndexManager.java` + `Index.java`
   - 看索引异步更新和前缀/范围查找。

---

## 4. 新人必须理解的 4 个概念

### 4.1 行有效位 vs 列空值位
- 行有效位（`validBits`）：表示一整行逻辑是否存在（删除常是置无效）。
- 列空值位（`colNullBits`）：表示某列某行是否为 `null`。

> 很多“为什么查询结果不对”都和这两种位图语义混淆有关。

### 4.2 快照读
查询常先拿 `TableSnapshot`，减少长时间持锁，提升并发读性能。

### 4.3 列实现差异
- `Int/Long/Double/Object`：通用列实现。
- `StringColumn`：字典编码，可选压缩。
- `RLEInt/RLELong`：压缩友好，随机写能力受限。

### 4.4 索引不是主路径必需
核心功能在 `HyperColuTable + QueryEngine` 就能跑；索引是加速层，先掌握基础再看 `indexable`。

---

## 5. 环境与运行

## 5.1 运行测试

```bash
mvn test
```

如果你在受限环境下遇到 Maven 仓库访问问题（如 403），优先在可访问 Maven Central 的网络环境重试。

## 5.2 常见命令

```bash
# 看核心文件
rg --files src/main/java/jl/table

# 只跑核心表测试
mvn -Dtest=HyperColuTableTest test

# 只跑查询测试
mvn -Dtest=QueryEngineTest test
```

---

## 6. 第一周学习计划（可执行）

### Day 1-2：核心读写
- 完整读 `HyperColuTable` + `ColumnFamily`。
- 画出一张“insert 到底做了什么”的流程图。

### Day 3：查询路径
- 读 `TableSnapshot` + `QueryEngine`。
- 手动构造 10 行数据，验证 groupBy 和 join 输出。

### Day 4：索引路径
- 读 `indexable` 包。
- 验证 where/range 查询是否命中索引回退逻辑。

### Day 5：序列化与边界
- 读 `Serializer`。
- 关注哪些功能是完整实现，哪些是占位。

---

## 7. 适合新人的首批任务

1. **补 README 基础说明**：增加架构图、快速开始、最小示例。
2. **增强窗口函数测试**：当前示例偏展示，断言还可更系统化。
3. **完善 CSV/Parquet 支持**：`Serializer` 里这部分仍可扩展。
4. **清理无用 import/注释代码块**：提高可维护性。

---

## 8. 提交前检查清单

- [ ] 测试能跑（至少跑改动相关测试）
- [ ] 并发路径没有引入显式竞争
- [ ] 对 `validBits/colNullBits` 语义无误
- [ ] 新增 API 有对应测试
- [ ] PR 描述写清楚“行为变化 + 风险 + 验证方式”

---

## 9. 你可以向老同学请教的高价值问题

- `snapshot` 当前一致性语义是“读已提交快照”还是“弱一致快照”？
- 索引异步更新是否接受短时间读写不一致窗口？
- string 列字典是否需要做冷热分层或 LRU 更精细化控制？
- 未来更偏 OLAP（批量查询）还是 HTAP（读写混合）？

明确这些方向后，你会更容易判断后续优化优先级。
