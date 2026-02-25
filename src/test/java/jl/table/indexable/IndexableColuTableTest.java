package jl.table.indexable;

import jl.table.Row;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class IndexableColuTableTest {

    private IndexableColuTable table;

    @BeforeEach
    void setUp() {
        table = new IndexableColuTable(Arrays.asList("id", "dept", "salary"), null, true);
        table.createIndex(table.columnFamily,"dept");
        table.createIndex(table.columnFamily,"salary");

        // 预填充数据
        table.insertRow(Arrays.asList(1, "Tech", 50000));
        table.insertRow(Arrays.asList(2, "Sales", 60000));
        table.insertRow(Arrays.asList(3, "Tech", 75000));
        table.insertRow(Arrays.asList(4, "HR", 45000));
        table.insertRow(Arrays.asList(5, "Sales", 62000));
    }

    @Test
    @DisplayName("where 方法应能利用索引正确过滤数据")
    void testWhereWithIndex() throws InterruptedException {
        // 等待异步索引完成
        TimeUnit.MILLISECONDS.sleep(200);

        IndexableColuTable techDept = table.where("dept", "Tech");
        assertEquals(2, techDept.getRowCount());
        assertEquals(1, techDept.getCell(0, 0));
        assertEquals(3, techDept.getCell(1, 0));
    }

    @Test
    @DisplayName("whereRange 方法应能正确执行范围查询")
    void testWhereRange() throws InterruptedException {
        // 等待异步索引完成
        TimeUnit.MILLISECONDS.sleep(200);

        IndexableColuTable salaryRange = table.whereRange("salary", 55000, true, 76000, false);
        assertEquals(3, salaryRange.getRowCount());
        assertEquals(2, salaryRange.getCell(0, 0)); // 60000
        assertEquals(5, salaryRange.getCell(1, 0)); // 62000
        assertEquals(3, salaryRange.getCell(2, 0)); // 75000
    }

    @Test
    @DisplayName("where(Predicate) 应能正确过滤数据")
    void testWhereWithPredicate() {
        IndexableColuTable result = table.where(row -> ((String) row.get("dept")).equals("Sales"));
        assertEquals(2, result.getRowCount());
    }

    @Test
    @DisplayName("selectAs 应能正确投影列")
    void testSelectAs() {
        IndexableColuTable result = table.selectAs("id as newId", "salary");
        assertEquals(5, result.getRowCount());
        assertTrue(result.columnFamily.getColIndex().containsKey("newId"));
        assertTrue(result.columnFamily.getColIndex().containsKey("salary"));
        assertFalse(result.columnFamily.getColIndex().containsKey("dept"));
    }

    @Test
    @DisplayName("update 方法应能正确更新数据和索引")
    void testUpdate() throws InterruptedException {
        // 等待初始索引完成
        TimeUnit.MILLISECONDS.sleep(200);

        // 初始状态验证
        assertEquals(2, table.where("dept", "Tech").getRowCount());
        table.printTable();
        // 执行更新
        table.update(
            Collections.singletonMap("dept", "Engineering"),
            Collections.singletonList("id"),
            Collections.singletonList(1)
        );
        table.printTable();
        // 等待异步索引更新完成
        TimeUnit.MILLISECONDS.sleep(200);

        // 验证更新结果
        assertEquals("Engineering", table.getCell(0, 1));
        assertEquals(1, table.where("dept", "Tech").getRowCount());
        assertEquals(1, table.where("dept", "Engineering").getRowCount());
    }

    @Test
    @DisplayName("delete 方法应能正确删除数据和索引")
    void testDelete() throws InterruptedException {
        // 等待初始索引完成
        TimeUnit.MILLISECONDS.sleep(200);

        // 初始状态验证
        assertEquals(2, table.where("dept", "Sales").getRowCount());
        assertEquals(5, table.getRowCount());
        // 执行删除
        table.delete(
            Collections.singletonList("id"),
            Collections.singletonList(2)
        );

        // 等待异步索引更新完成
        TimeUnit.MILLISECONDS.sleep(200);

        // 验证删除结果
        assertFalse(table.isValid(1)); // 第二行 (index 1) 应该被标记为无效
        assertEquals(1, table.where("dept", "Sales").getRowCount());
        // Compact 后验证
        table.compact();

        assertEquals(4, table.getRowCount());
        assertEquals(1, table.where("dept", "Sales").getRowCount());
    }
}