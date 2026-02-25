// ====================== IndexableColuTable.java ======================
// 列式表，支持 Bloom 优化、范围查询索引、异步索引更新、写入性能优化


package jl.table.indexable;

import jl.table.*;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;
import java.util.function.Predicate;
import java.util.zip.*;

public class IndexableColuTable extends HyperColuTable {


    final IndexManager indexManager;
    private final ExecutorService writeOptimizer = Executors.newFixedThreadPool(Math.max(2, Runtime.getRuntime().availableProcessors() / 2));

    public IndexableColuTable(List<String> names) { this(names, null, false); }

    public IndexableColuTable(List<String> names, List<Byte> types, boolean enableBloom) {
        super(names, types,  enableBloom);
        this.indexManager = new IndexManager(this);

    }

    // ====================== 写入优化 + 异步索引 ======================
    public void insertRow(List<Object> data) {
            int r = rowCount.get();
          super.insertRow(data);
            // 异步更新索引（写入不阻塞）
            TupleKey key = new TupleKey(data.toArray());
            indexManager.asyncAdd(r, key);

    }
    public void insertRows(List<List<Object>> batch) {
        if (batch.isEmpty()) return;

        for (List<Object> data : batch) {
            insertRow(data);

        }
    }



    // ====================== 索引 API ======================
    public void createIndex(ColumnFamily cf, String... cols) {
//        long writeLock = globalLock.writeLock();
        try {
            indexManager.createIndex(cf, cols);
        } finally {
//            globalLock.unlockWrite(writeLock);
        }
    }

    // ====================== 过滤 API（Bloom + 索引 + 范围） ======================
    public IndexableColuTable where(String col, Object value) {
        return IndexableQueryEngine.filter(this, Collections.singletonList(col), Collections.singletonList(value), null);
    }

    public IndexableColuTable where(List<String> cols, List<Object> values) {
        return IndexableQueryEngine.filter(this, cols, values, null);
    }

    public IndexableColuTable where(Predicate<Row> p) {
        return IndexableQueryEngine.filter(this, Collections.emptyList(), Collections.emptyList(), p);
    }

    public IndexableColuTable whereRange(String col, Object lower, boolean lowerInc, Object upper, boolean upperInc) {
        return IndexableQueryEngine.rangeFilter(this, col, lower, lowerInc, upper, upperInc);
    }

    public IndexableColuTable selectAsWithFilter(Predicate<Row> filter, String... expressions) {
        return IndexableQueryEngine.selectAsWithFilter(this, filter, expressions);
    }

    public IndexableColuTable selectAs(String... expressions) {
        return selectAsWithFilter(null, expressions);
    }

    // ====================== 更新 / 删除（异步索引） ======================
    public void update(Map<String, Object> setMap, List<String> whereCols, List<Object> whereValues) {
        TableSnapshot snap = snapshot();

        for (int r = 0; r < snap.getRowCount(); r++) {
            if (!snap.isValid(r)) continue;
            boolean match = true;
            for (int i = 0; i < whereCols.size(); i++) {
                if (!Objects.equals(snap.getCell(r, whereCols.get(i)), whereValues.get(i))) {
                    match = false;
                    break;
                }
            }
            if (match) {
                for (Map.Entry<String, Object> e : setMap.entrySet()) {
                    setCell(r, requireCol(e.getKey()), e.getValue());
                }
                indexManager.asyncRemove(r); // 异步移除旧索引
                // 异步添加新索引（在 setCell 后）
                indexManager.asyncAdd(r, new TupleKey(snap.getRow(r).toArray()));
            }
        }
    }

    public void delete(List<String> whereCols, List<Object> whereValues) {
        TableSnapshot snap = snapshot();
        for (int r = 0; r < snap.getRowCount(); r++) {
            if (!snap.isValid(r)) continue;
            boolean match = true;
            for (int i = 0; i < whereCols.size(); i++) {
                if (!Objects.equals(snap.getCell(r, whereCols.get(i)), whereValues.get(i))) {
                    match = false;
                    break;
                }
            }
            if (match) {
                setValidBit(r, false);
                indexManager.asyncRemove(r);
            }
        }
    }

    // ====================== 基础 API ======================
//    public Object getCell(int row, int col) {
//        globalLock.readLock().lock();
//        try {
//            Lock sl = stripedLock.readLock(col);
//            sl.lock();
//            try {
//                if (!isValid(row) || columnFamily.isNullBit(col, row)) return null;
//                return columnFamily.get(col, row);
//            } finally { sl.unlock(); }
//        } finally { globalLock.readLock().unlock(); }
//    }
//
//    public void setCell(int row, int col, Object value) {
//        globalLock.readLock().lock();
//        try {
//            Lock sl = stripedLock.writeLock(col);
//            sl.lock();
//            try {
//                columnFamily.set(col, row, value);
//                if (bloomEnabled && columnFamily.bloomFilters.get(col) != null) columnFamily.bloomFilters.get(col).add(value);
//            } finally { sl.unlock(); }
//        } finally { globalLock.readLock().unlock(); }
//    }




    @Override public void close() {
        super.close();
        writeOptimizer.shutdown();
        indexManager.close();
    }
    public void compact() {
        super.compact();
        indexManager.rebuildAllIndexes();
    }

}