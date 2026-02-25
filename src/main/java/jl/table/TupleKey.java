package jl.table;

import jl.table.indexable.IndexableColuTable;

import java.io.Serializable;
import java.util.*;

public final class TupleKey implements Serializable {
    private final Object[] values;
    private final int hash;

    public TupleKey(Object... vals) {
        this.values = (vals == null ? new Object[0] : Arrays.copyOf(vals, vals.length));
        int h = 1;
        for (Object v : values) h = 31 * h + (v == null ? 0 : v.hashCode());
        this.hash = h;
    }

    public TupleKey(List<Object> list) {
        this(list == null ? new Object[0] : list.toArray(new Object[0]));
    }

    @Override public int hashCode() { return hash; }
    public TupleKey prefix(int len) {
        if (len >= values.length) return this;
        return new TupleKey(Arrays.copyOf(values, len));
    }
    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TupleKey)) return false;
        return Arrays.equals(values, ((TupleKey) o).values);
    }

    public Object get(int i) { return values[i]; }
    public int size() { return values.length; }
}