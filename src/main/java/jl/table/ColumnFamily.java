// ====================== ColumnFamily.java ======================
// (可作为独立文件或 HyperColuTable 的静态嵌套类)
// 负责管理所有列存储、null bitmap、bloom filter

package jl.table;

import java.util.*;
import java.util.concurrent.*;
//import  jl.table.HyperColuTable.*;

public final class ColumnFamily {
    final List<String> colNames;

    public Map<String, Integer> getColIndex() {
        return colIndex;
    }

    public int getColumnIndex(String colName) {
        return colIndex.getOrDefault(colName, -1);
    }
    final Map<String, Integer> colIndex;
    public final List<Byte> colTypeList;
    final List<Column> columns;
    final List<long[]> colNullBits;
    public final List<BloomFilter> bloomFilters;
    private int bitWords = 16;   // 与 HyperColuTable 同步

    ColumnFamily(List<String> names, List<Byte> types, boolean enableBloom) {
        if (names == null || names.isEmpty()) throw new IllegalArgumentException("列名不能为空");
        this.colNames = new ArrayList<>(names);
        this.colIndex = new ConcurrentHashMap<>();
        this.colTypeList = new ArrayList<>();
        this.columns = new ArrayList<>();
        this.colNullBits = new ArrayList<>();
        this.bloomFilters = new ArrayList<>();

        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            if (colIndex.containsKey(name)) throw new IllegalArgumentException("重复列名: " + name);
            colIndex.put(name, i);
            byte t = (types != null && i < types.size()) ? types.get(i) : ColuCore.ColType.OBJECT;
            colTypeList.add(t);
            columns.add(HyperColuTable.createCol(t, false));
            colNullBits.add(new long[bitWords]);
            bloomFilters.add(enableBloom ? new BloomFilter(1024) : null);
        }
    }

    // 委托核心方法
    Column getColumn(int idx) { return columns.get(idx); }
    long[] getNullBits(int col) { return colNullBits.get(col); }
    BloomFilter getBloomFilter(int col) { return bloomFilters.get(col); }

    void append(int col, Object value, int row) {
        columns.get(col).append(value);
        if (value == null) setNullBit(col, row, true);
    }

    Object get(int col, int row) {
        if (isNullBit(col, row)) return null;
        return columns.get(col).get(row);
    }

    void set(int col, int row, Object value) {
        if (value == null) {
            setNullBit(col, row, true);
            return;
        }
        setNullBit(col, row, false);
        columns.get(col).set(row, value);
    }

    // null / valid bit 操作（与原代码一致）
    void ensureBitWords(int neededRows) {
        int needed = (neededRows >>> 6) + 2;
        if (needed <= bitWords) return;
        int newSize = Math.max(needed, bitWords << 1);
        for (int i = 0; i < colNullBits.size(); i++) {
            colNullBits.set(i, Arrays.copyOf(colNullBits.get(i), newSize));
        }
        bitWords = newSize;
    }

    void setNullBit(int col, int row, boolean isNull) {
        ensureBitWords(row + 1);
        long[] arr = colNullBits.get(col);
        if (isNull) arr[row >>> 6] |= (1L << (row & 63));
        else arr[row >>> 6] &= ~(1L << (row & 63));
    }

    boolean isNullBit(int col, int row) {
        if (row < 0 || row >= bitWords * 64) return true;
        long[] arr = colNullBits.get(col);
        return (arr[row >>> 6] & (1L << (row & 63))) != 0;
    }

    void compactToNewFamily() {
        // compact 逻辑由 HyperColuTable 调用，此处预留
    }

    int size() { return colNames.size(); }
}