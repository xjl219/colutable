package jl.table.column;

import jl.table.Column;

import java.util.ArrayList;
import java.util.List;

public abstract class ChunkedColumn implements Column {
    public Object getChunk(int i) {
        return chunks.get(i);
    }

    protected final List<Object> chunks = new ArrayList<>();
        protected int size;
        protected void ensureCapacityForIndex(int index) {
            int chunkIndex = ci(index);
            if (chunkIndex >= chunks.size()) {
                synchronized (chunks) { // Lock only on the rare occasion of chunk creation
                    while (chunkIndex >= chunks.size()) {
                        chunks.add(allocChunk());
                    }
                }
            }
        }
        @Override public int size() { return size; }
        public int ci(int i) { return i / CHUNK_SIZE; }
    public int ii(int i) { return i % CHUNK_SIZE; }
        protected void ensureChunk() {
            if (chunks.size() * CHUNK_SIZE <= size) chunks.add(allocChunk());
        }
        protected abstract Object allocChunk();

    }