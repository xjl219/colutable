package jl.table;

import java.util.StringJoiner;

public final class Row {
    private final TableSnapshot snap;
    private final int rowIndex;

    public Row(TableSnapshot snap, int rowIndex) {
        this.snap = snap;
        this.rowIndex = rowIndex;
    }

    public Object get(String col) {
        return snap.getCell(rowIndex, col);
    }

    public Object get(int col) {
        return snap.getCell(rowIndex, col);
    }

    public boolean isNull(String col) {
        return snap.isNull(snap.source.requireCol(col), rowIndex);
    }

    public Object[] toArray() {
        Object[] result = new Object[snap.getColumnNames().size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = get(i);
        }
        return result;
    }
    @Override
    public String toString() {
        StringJoiner sj = new StringJoiner(",");
        for (String colName : snap.getColumnNames()) {
            sj.add(colName + ":" + String.valueOf(get(colName)));
        }
        return sj.toString();
    }
}