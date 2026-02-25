package jl.table;

import jl.table.indexable.IndexableColuTable;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.Serializable;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;


public final class BloomFilter implements Serializable {
    // OPTIMIZATION: Use AtomicLongArray for thread-safe bit setting.
    private final AtomicLongArray bits;
    private final int bitCount;
    // OPTIMIZATION: Use AtomicLong for thread-safe item counting.
    private final AtomicLong itemCount;
    private static final int BLOOM_BITS_PER_ELEMENT = 10;   // ~1% false-positive rate
    private static final int BLOOM_HASH_COUNT = 3;

    public BloomFilter(int expectedItems) {
        int bc = Math.max(64, expectedItems * BLOOM_BITS_PER_ELEMENT);
        this.bitCount = bc;
        this.bits = new AtomicLongArray((bc + 63) / 64);
        this.itemCount = new AtomicLong(0);
    }

    public void add(Object value) {
        if (value == null) return;
        int h = mix(value.hashCode());
        boolean anyNew = false;
        for (int i = 0; i < BLOOM_HASH_COUNT; i++) {
            int idx = (Math.abs(h + i * 0x9e3779b9) % bitCount);
            int word = idx >>> 6;
            long mask = 1L << (idx & 63);

            // OPTIMIZATION: Use a CAS loop for atomic bit setting.
            long currentWord;
            long newWord;
            do {
                currentWord = bits.get(word);
                newWord = currentWord | mask;
                if (newWord == currentWord) break; // Bit is already set
            } while (!bits.compareAndSet(word, currentWord, newWord));

            if (newWord != currentWord) {
                anyNew = true;
            }
        }
        if (anyNew) itemCount.incrementAndGet();
    }

    public boolean mightContain(Object value) {
        if (value == null) return true;
        int h = mix(value.hashCode());
        for (int i = 0; i < BLOOM_HASH_COUNT; i++) {
            int idx = (Math.abs(h + i * 0x9e3779b9) % bitCount);
            if ((bits.get(idx >>> 6) & (1L << (idx & 63))) == 0) return false;
        }
        return true;
    }

    public long getItemCount() {
        return itemCount.get();
    }

    // ... (clear, estimateFalsePositiveRate, mix, writeTo, readFrom are mostly unchanged, but need to handle Atomic types)
    public void clear() {
        for (int i = 0; i < bits.length(); i++) bits.set(i, 0L);
        itemCount.set(0);
    }

    void writeTo(DataOutputStream dos) throws IOException {
        dos.writeLong(itemCount.get());
        dos.writeInt(bitCount);
        dos.writeInt(bits.length());
        for (int i = 0; i < bits.length(); i++) dos.writeLong(bits.get(i));
    }

    static BloomFilter readFrom(DataInputStream dis) throws IOException {
        long items = dis.readLong();
        int bc = dis.readInt();
        int len = dis.readInt();
        BloomFilter bf = new BloomFilter(Math.max(64, bc / BLOOM_BITS_PER_ELEMENT));
        for (int i = 0; i < len; i++) bf.bits.set(i, dis.readLong());
        bf.itemCount.set(items);
        return bf;
    }

    private static int mix(int h) {
        h ^= h >>> 16;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        h *= 0xc2b2ae35;
        h ^= h >>> 16;
        return h;
    }
}

/*

public static final class BloomFilter implements Serializable {
    private final long[] bits;
    private final int bitCount;
    private long itemCount;

    public BloomFilter(int expectedItems) {
        int bc = Math.max(64, expectedItems * 10);
        this.bitCount = bc;
        this.bits = new long[(bc + 63) / 64];
    }

    public void add(Object value) {
        if (value == null) return;
        int h = mix(value.hashCode());
        for (int i = 0; i < 3; i++) {
            int idx = Math.abs(h + i * 0x9e3779b9) % bitCount;
            bits[idx >>> 6] |= (1L << (idx & 63));
        }
        itemCount++;
    }

    public boolean mightContain(Object value) {
        if (value == null) return true;
        int h = mix(value.hashCode());
        for (int i = 0; i < 3; i++) {
            int idx = Math.abs(h + i * 0x9e3779b9) % bitCount;
            if ((bits[idx >>> 6] & (1L << (idx & 63))) == 0) return false;
        }
        return true;
    }

    private static int mix(int h) {
        h ^= h >>> 16;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        h *= 0xc2b2ae35;
        h ^= h >>> 16;
        return h;
    }

    public void writeTo(DataOutputStream dos) throws IOException {
        dos.writeLong(itemCount);
        dos.writeInt(bitCount);
        dos.writeInt(bits.length);
        for (long w : bits) dos.writeLong(w);
    }

    public static IndexableColuTable.BloomFilter readFrom(DataInputStream dis) throws IOException {
        long ic = dis.readLong();
        int bc = dis.readInt();
        int len = dis.readInt();
        IndexableColuTable.BloomFilter bf = new IndexableColuTable.BloomFilter(Math.max(64, bc / 10));
        for (int i = 0; i < len; i++) bf.bits[i] = dis.readLong();
        bf.itemCount = ic;
        return bf;
    }
}*/
