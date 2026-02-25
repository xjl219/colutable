package jl.table.column;

import jl.table.ColuCore;

public final class IntColumn extends ChunkedColumn {
    @Override
    protected Object allocChunk() {
        return new int[CHUNK_SIZE];
    }

    @Override
    public void append(Object v) {
        ensureChunk();
        ((int[]) chunks.get(ci(size)))[ii(size)] = v == null ? 0 : ((Number) v).intValue();
        size++;
    }

    @Override
    public Object get(int i) {
        return ((int[]) chunks.get(ci(i)))[ii(i)];
    }

    @Override
    public void set(int i, Object v) {
        ensureCapacityForIndex(i);
        ((int[]) chunks.get(ci(i)))[ii(i)] = v == null ? 0 : ((Number) v).intValue();
    }

    public int getRaw(int i) {
        return ((int[]) chunks.get(ci(i)))[ii(i)];
    }

    public long sum() {
        long s = 0;
        for (int c = 0; c < chunks.size(); c++) {
            int[] arr = (int[]) chunks.get(c);
            int lim = (c == chunks.size() - 1) ? (size % CHUNK_SIZE == 0 ? CHUNK_SIZE : size % CHUNK_SIZE) : CHUNK_SIZE;
            for (int j = 0; j < lim; j++) s += arr[j];
        }
        return s;
    }

    @Override
    public IntColumn copy() {
        IntColumn c = new IntColumn();
        for (Object ch : chunks) c.chunks.add(((int[]) ch).clone());
        c.size = size;
        return c;
    }

    @Override
    public byte type() {
        return ColuCore.ColType.INT;
    }
}