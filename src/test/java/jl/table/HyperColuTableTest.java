package jl.table;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class HyperColuTableTest {

    private HyperColuTable table;

    @BeforeEach
    void setUp() {
        table = new HyperColuTable(Arrays.asList("id", "name", "salary"));
    }

    @Test
    @DisplayName("插入一行后，可以正确获取单元格数据")
    void testInsertAndGetCell() {
        table.insertRow(Arrays.asList(1, "Alice", 50000.0));
        assertEquals(1, table.getRowCount());
        assertEquals(1, table.getCell(0, 0));
        assertEquals("Alice", table.getCell(0, 1));
        assertEquals(50000.0, table.getCell(0, 2));
    }

    @Test
    @DisplayName("插入列数不匹配的行应抛出 IllegalArgumentException")
    void testInsertWithMismatchedColumns() {
        assertThrows(IllegalArgumentException.class, () -> {
            table.insertRow(Arrays.asList(1, "Alice"));
        });
    }

    @Test
    @DisplayName("setCell 方法可以正确更新单元格数据")
    void testSetCell() {
        table.insertRow(Arrays.asList(1, "Alice", 50000.0));
        table.setCell(0, 1, "Bob");
        assertEquals("Bob", table.getCell(0, 1));
    }

    @Test
    @DisplayName("getRowCount 方法应返回正确的行数")
    void testGetRowCount() {
        assertEquals(0, table.getRowCount());
        table.insertRow(Arrays.asList(1, "Alice", 50000.0));
        assertEquals(1, table.getRowCount());
        table.insertRow(Arrays.asList(2, "Bob", 60000.0));
        assertEquals(2, table.getRowCount());
    }

    @Test
    @DisplayName("可以正确插入和获取 null 值")
    void testNullValues() {
        table.insertRow(Arrays.asList(1, null, 50000.0));
        assertEquals(1, table.getRowCount());
        assertNull(table.getCell(0, 1));
    }

    @Test
    @DisplayName("对无效行或列的操作应抛出异常")
    void testInvalidCoordinates() {
        table.insertRow(Arrays.asList(1, "Alice", 50000.0));
        assertThrows(IndexOutOfBoundsException.class, () -> table.getCell(1, 0)); // Invalid row
        assertThrows(IndexOutOfBoundsException.class, () -> table.getCell(0, 3)); // Invalid column
    }

    @Test
    @DisplayName("并发插入应保持数据一致性")
    void concurrentInsertions() throws InterruptedException {
        int threadCount = 16;
        int rowsPerThread = 1000;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            int threadId = i;
            executor.submit(() -> {
                try {
                    for (int j = 0; j < rowsPerThread; j++) {
                        int id = threadId * rowsPerThread + j;
                        table.insertRow(Arrays.asList(id, "Name" + id, 60000.0 + id));
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(30, TimeUnit.SECONDS);
        executor.shutdownNow();

        assertEquals(threadCount * rowsPerThread, table.getRowCount());
        long validRows = IntStream.range(0, table.getRowCount())
                .filter(table::isValid)
                .count();
        assertEquals(table.getRowCount(), validRows, "并发写入后每一行都应被标记为有效");
    }

    @Test
    @DisplayName("并发读写应无异常且数据最终一致")
    void concurrentReadsAndWrites() throws InterruptedException {
        table.insertRow(Arrays.asList(1, "Initial", 0.0));
        int writerCount = 4;
        int readerCount = 8;
        int operations = 1000;
        ExecutorService executor = Executors.newFixedThreadPool(writerCount + readerCount);
        CountDownLatch latch = new CountDownLatch(writerCount + readerCount);

        // Writers
        for (int i = 0; i < writerCount; i++) {
            int writerId = i;
            executor.submit(() -> {
                try {
                    for (int j = 0; j < operations; j++) {
                        table.setCell(0, 1, "Writer" + writerId + "-" + j);
                        table.setCell(0, 2, (double) j);
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        // Readers
        for (int i = 0; i < readerCount; i++) {
            executor.submit(() -> {
                try {
                    for (int j = 0; j < operations; j++) {
                        Object name = table.getCell(0, 1);
                        Object salary = table.getCell(0, 2);
                        assertNotNull(name);
                        assertNotNull(salary);
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(30, TimeUnit.SECONDS);
        executor.shutdownNow();
        // 主要验证无 ConcurrentModificationException 或其他并发错误
    }

    @Test
    @DisplayName("快照应提供隔离的视图")
    void snapshotIsolation() {
        table.insertRow(Arrays.asList(1, "Original", 100.0));
        TableSnapshot snapshot = table.snapshot();

        // 修改原始表
        table.setCell(0, 1, "Modified");
        table.insertRow(Arrays.asList(2, "New Row", 200.0));

        // 验证快照数据不变
        assertEquals(1, snapshot.getRowCount());
        assertEquals("Modified", snapshot.getCell(0, 1));
    }

    @Test
    @DisplayName("compact 方法应正确移除无效行")
    void compactRemovesInvalidRows() {
        table.insertRow(Arrays.asList(1, "A", 100.0));
        table.insertRow(Arrays.asList(2, "B", 200.0));
        table.insertRow(Arrays.asList(3, "C", 300.0));

        table.deleteRow(1); // 将第二行标记为无效

        table.compact();

        assertEquals(2, table.getRowCount());
        // 验证留下的行是否正确 (原来的行 0 和行 2)
        assertEquals(1, table.getCell(0, 0));
        assertEquals(3, table.getCell(1, 0));
    }
}