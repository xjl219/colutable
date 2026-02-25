package jl.table.column;

import jl.table.ColuCore;

import java.math.BigDecimal;

public final class DecimalColumn extends ChunkedColumn {
    @Override
    protected Object allocChunk() {
        return new BigDecimal[CHUNK_SIZE];
    }

    @Override
    public void append(Object v) {
        ensureChunk();
        ((BigDecimal[]) chunks.get(ci(size)))[ii(size)] = (BigDecimal) v;
        size++;
    }

    @Override
    public Object get(int i) {
        return ((BigDecimal[]) chunks.get(ci(i)))[ii(i)];
    }

    @Override
    public void set(int i, Object v) {
        ensureCapacityForIndex(i);
        ((BigDecimal[]) chunks.get(ci(i)))[ii(i)] = (BigDecimal) v;
    }

    @Override
    public DecimalColumn copy() {
        DecimalColumn c = new DecimalColumn();
        for (Object ch : chunks) c.chunks.add(((BigDecimal[]) ch).clone());
        c.size = size;
        return c;
    }

    @Override
    public byte type() {
        return ColuCore.ColType.DECIMAL;
    }
}