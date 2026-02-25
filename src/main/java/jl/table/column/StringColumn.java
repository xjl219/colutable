package jl.table.column;

import jl.table.ColuCore;

import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CopyOnWriteArrayList;
import jl.table.FastCodec;

public final class StringColumn extends ChunkedColumn {
    private final boolean compressed;
    private final Map<String, Integer> dict;

    public List<Object> getInvDict() {
        return invDict;
    }

    final List<Object> invDict;   // Object = byte[] or String
    private final ConcurrentMap<Integer, String> decompressedCache;
    private static final int CACHE_CAPACITY = 4096;

    public StringColumn(boolean compressed) {
        this.compressed = compressed;
        this.dict = new ConcurrentHashMap<>();
        this.invDict = new CopyOnWriteArrayList<>();
        this.decompressedCache = new ConcurrentHashMap<>();
    }

    @Override
    protected Object allocChunk() {
        return new int[CHUNK_SIZE];
    }

    @Override
    public void append(Object v) {
        ensureChunk();
        int code = encodeString((String) v);
        ((int[]) chunks.get(ci(size)))[ii(size)] = code;
        size++;
    }

    private int encodeString(String s) {
        if (s == null) s = "";
        Integer code = dict.get(s);
        if (code == null) {
            synchronized (this) {
                code = dict.get(s);
                if (code == null) {
                    code = invDict.size();
                    if (compressed) {
                        invDict.add(FastCodec.compressString(s));
                    } else {
                        invDict.add(s);
                    }
                    dict.put(s, code);
                }
            }
        }
        return code;
    }

    @Override
    public Object get(int i) {
        int code = ((int[]) chunks.get(ci(i)))[ii(i)];
        return decodeCode(code);
    }

    private String decodeCode(int code) {
        if (code < 0 || code >= invDict.size()) return null;
        if (!compressed) return (String) invDict.get(code);
        String cached = decompressedCache.get(code);
        if (cached != null) return cached;
        byte[] b = (byte[]) invDict.get(code);
        String s = FastCodec.decompressString(b);
        if (decompressedCache.size() > CACHE_CAPACITY) {
            Iterator<Integer> it = decompressedCache.keySet().iterator();
            int removed = 0;
            while (it.hasNext() && removed < CACHE_CAPACITY / 2) {
                it.next();
                it.remove();
                removed++;
            }
        }
        decompressedCache.put(code, s);
        return s;
    }

    @Override
    public void set(int i, Object v) {
        ensureCapacityForIndex(i);
        int code = encodeString((String) v);
        ((int[]) chunks.get(ci(i)))[ii(i)] = code;
    }

    @Override
    public StringColumn copy() {
        StringColumn c = new StringColumn(compressed);
        for (Object ch : chunks) c.chunks.add(((int[]) ch).clone());
        c.size = this.size;
        c.dict.putAll(this.dict);
        c.invDict.addAll(this.invDict);
        return c;
    }

    @Override
    public byte type() {
        return ColuCore.ColType.STRING;
    }

    @Override
    public double compressionRatio() {
        if (!compressed || invDict.isEmpty()) return 0.0;
        long raw = 0, cmp = 0;
        for (int i = 0; i < invDict.size(); i++) {
            byte[] b = (byte[]) invDict.get(i);
            cmp += b.length;
            String s = FastCodec.decompressString(b);
            if (s != null) raw += s.getBytes(StandardCharsets.UTF_8).length;
        }
        return raw == 0 ? 0.0 : 1.0 - (double) cmp / raw;
    }

    public int dictionarySize() {
        return invDict.size();
    }

    public boolean isCompressed() {
        return compressed;
    }
}