package jl.table.column;

import jl.table.ColuCore;

public final class ObjectColumn extends ChunkedColumn {
    @Override
    protected Object allocChunk() {
        return new Object[CHUNK_SIZE];
    }

    @Override
    public void append(Object v) {
        ensureChunk();
        ((Object[]) chunks.get(ci(size)))[ii(size)] = v;
        size++;
    }

    @Override
    public Object get(int i) {
        return ((Object[]) chunks.get(ci(i)))[ii(i)];
    }

    @Override
    public void set(int i, Object v) {
        ensureCapacityForIndex(i);
        ((Object[]) chunks.get(ci(i)))[ii(i)] = v;
    }

    @Override
    public ObjectColumn copy() {
        ObjectColumn c = new ObjectColumn();
        for (Object ch : chunks) c.chunks.add(((Object[]) ch).clone());
        c.size = size;
        return c;
    }

    @Override
    public byte type() {
        return ColuCore.ColType.OBJECT;
    }
}