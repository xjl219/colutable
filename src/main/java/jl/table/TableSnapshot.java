// ====================== TableSnapshot.java ======================
// 轻量 MVCC 视图，查询时瞬间释放全局读锁

package jl.table;

import java.util.*;

public  class TableSnapshot {
    final HyperColuTable source;
    private final int rowCount;
    private final long[] validBits;           // 浅拷贝
    private final ColumnFamily family;        // 只读引用

    TableSnapshot(HyperColuTable table) {
        this.source = table;
        this.rowCount = table.rowCount.get();
        this.validBits = Arrays.copyOf(table.validBits, table.validBits.length);
        this.family = table.columnFamily;
    }

    public int getRowCount() { return rowCount; }
    public boolean isValid(int row) {
        return row >= 0 && row < rowCount && (validBits[row >>> 6] & (1L << (row & 63))) != 0;
    }

    public Object getCell(int row, int col) {
        if (!isValid(row) || isNull(col, row)) return null;
        return family.getColumn(col).get(row);
    }

    public Object getCell(int row, String colName) {
        return getCell(row, requireCol(colName));
    }

    public boolean isNull(int col, int row) {
        if (row < 0 || row >= rowCount) return true;
        return family.isNullBit(col, row);
    }

    public List<String> getColumnNames() { return Collections.unmodifiableList(family.colNames); }
    public int requireCol(String name) {
        Integer idx = family.colIndex.get(name);
        if (idx == null) throw new IllegalArgumentException("列不存在: " + name);
        return idx;
    }

    public Row getRow(int row) {
        return new Row(this, row);
    }
    ColumnFamily getColumnFamily() { return family; }
    HyperColuTable getSource() { return source; }   // 用于 iterator 等
}