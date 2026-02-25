package jl.table.column;

import jl.table.ColuCore;

public final class LongColumn extends ChunkedColumn {
    @Override
    protected Object allocChunk() {
        return new long[CHUNK_SIZE];
    }

    @Override
    public void append(Object v) {
        ensureChunk();
        ((long[]) chunks.get(ci(size)))[ii(size)] = v == null ? 0L : ((Number) v).longValue();
        size++;
    }

    @Override
    public Object get(int i) {
        return ((long[]) chunks.get(ci(i)))[ii(i)];
    }

    @Override
    public void set(int i, Object v) {
        ensureCapacityForIndex(i);
        ((long[]) chunks.get(ci(i)))[ii(i)] = v == null ? 0L : ((Number) v).longValue();
    }

    public long getRaw(int i) {
        return ((long[]) chunks.get(ci(i)))[ii(i)];
    }

    @Override
    public LongColumn copy() {
        LongColumn c = new LongColumn();
        for (Object ch : chunks) c.chunks.add(((long[]) ch).clone());
        c.size = size;
        return c;
    }

    @Override
    public byte type() {
        return ColuCore.ColType.LONG;
    }
}