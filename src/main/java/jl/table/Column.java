package jl.table;

public interface Column {
        int CHUNK_SIZE = 8192;
        void   append(Object value);
        Object get(int index);
        void   set(int index, Object value);
        int    size();
        Column copy();
        byte   type();
        default double compressionRatio() { return 0.0; }
    }
