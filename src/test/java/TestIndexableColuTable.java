import jl.table.indexable.IndexableColuTable;

import java.util.*;

public class TestIndexableColuTable {
    public static void main(String[] args) {
        IndexableColuTable t = new IndexableColuTable(Arrays.asList("id", "dept", "city", "salary"), null, true);
        t.createIndex(t.columnFamily, "dept", "city");
        t.createIndex(t.columnFamily, "salary");
        long start = System.currentTimeMillis();
        List<List<Object>> batch = new ArrayList<>();
        for (int i = 0; i < 200_000; i++) {
//            batch.add(Arrays.asList(i, i % 5 == 0 ? "Sales" : "Tech", i % 3 == 0 ? "SH" : "BJ", 4000 + i % 6000));
                t.insertRow(Arrays.asList(i, i % 5 == 0 ? "Sales" : "Tech", i % 3 == 0 ? "SH" : "BJ", 4000 + i % 6000));
//            if (batch.size() == 1000) {
//                t.insertRows(batch);
//                batch.clear();
//            }
        }
//        if (!batch.isEmpty()) t.insertRows(batch);
        System.out.println("批量插入 20万行耗时: " + (System.currentTimeMillis() - start) + "ms");

//        t.createIndex("dept", "city");
//        t.createIndex("salary");

        start = System.currentTimeMillis();
        IndexableColuTable r = t.whereRange("salary", 5000, true, 9000, true);
//        r.printTable(10000);
        System.out.println("范围查询 salary [5000,9000] 结果行数: " + r.getRowCount() + " 耗时: " + (System.currentTimeMillis() - start) + "ms");

        start = System.currentTimeMillis();
        IndexableColuTable p = t.selectAsWithFilter(
            row -> ((Number) row.get("salary")).doubleValue() > 7000,
            "dept as department", "salary as total_sal"
        );
        System.out.println("投影+过滤结果行数: " + p.getRowCount() + " 耗时: " + (System.currentTimeMillis() - start) + "ms");

        start = System.currentTimeMillis();
        t.update(Collections.singletonMap("salary", 99999), Collections.singletonList("dept"), Collections.singletonList("Sales"));
        System.out.println("异步索引 update 耗时: " + (System.currentTimeMillis() - start) + "ms");

        start = System.currentTimeMillis();
        t.delete(Collections.singletonList("city"), Collections.singletonList("BJ"));
        System.out.println("异步索引 delete 耗时: " + (System.currentTimeMillis() - start) + "ms");

        t.compact();
        System.out.println("compact 后行数: " + t.getRowCount());
    }
}