package jl.table.column;

import jl.table.ColuCore;

public final class DoubleColumn extends ChunkedColumn {
    @Override
    protected Object allocChunk() {
        return new double[CHUNK_SIZE];
    }

    @Override
    public void append(Object v) {
        ensureChunk();
        ((double[]) chunks.get(ci(size)))[ii(size)] = v == null ? 0.0 : ((Number) v).doubleValue();
        size++;
    }

    @Override
    public Object get(int i) {
        return ((double[]) chunks.get(ci(i)))[ii(i)];
    }

    @Override
    public void set(int i, Object v) {
        ensureCapacityForIndex(i);
        ((double[]) chunks.get(ci(i)))[ii(i)] = v == null ? 0.0 : ((Number) v).doubleValue();
    }

    public double getRaw(int i) {
        return ((double[]) chunks.get(ci(i)))[ii(i)];
    }

    public double sum() {
        double s = 0;
        for (int c = 0; c < chunks.size(); c++) {
            double[] arr = (double[]) chunks.get(c);
            int lim = (c == chunks.size() - 1) ? (size % CHUNK_SIZE == 0 ? CHUNK_SIZE : size % CHUNK_SIZE) : CHUNK_SIZE;
            for (int j = 0; j < lim; j++) s += arr[j];
        }
        return s;
    }

    @Override
    public DoubleColumn copy() {
        DoubleColumn c = new DoubleColumn();
        for (Object ch : chunks) c.chunks.add(((double[]) ch).clone());
        c.size = size;
        return c;
    }

    @Override
    public byte type() {
        return ColuCore.ColType.DOUBLE;
    }
}