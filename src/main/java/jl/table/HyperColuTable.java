// ====================== HyperColuTable.java ======================
// 瘦身后的核心类（仅 ~450 行，保留全部原有 public API）

package jl.table;

import jl.table.column.*;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;
import java.util.zip.*;
import jl.table.ColuCore.WinFunc;

public class HyperColuTable implements AutoCloseable, Iterable<Row> {

    // ====================== 原有常量 & 类型（不变）=====================

    private static final int STRIPE_COUNT = 16;
    private static final int PARALLEL_FILTER_THRESHOLD = 4096;
    private static final int BLOOM_BITS_PER_ELEMENT   = 10;   // ~1% false-positive rate
    private static final int BLOOM_HASH_COUNT         = 3;
    private static final byte[] ARROW_MAGIC = "ARROW1\0\0".getBytes(StandardCharsets.US_ASCII);
    // ColType / AggFunc / WinFunc / JoinType / BloomFilter / FastCodec / StripedReadWriteLock



    // ─────────────────────────── Bloom Filter ───────────────────────────
   /* public static final class BloomFilter implements Serializable {
        private final long[] bits;
        private final int    bitCount;
        private long         itemCount;

        public BloomFilter(int expectedItems) {
            int bc = Math.max(64, expectedItems * BLOOM_BITS_PER_ELEMENT);
            this.bitCount = bc;
            this.bits     = new long[(bc + 63) / 64];
        }

        public void add(Object value) {
            if (value == null) return;
            int h = mix(value.hashCode());
            boolean anyNew = false;
            for (int i = 0; i < BLOOM_HASH_COUNT; i++) {
                int idx = (Math.abs(h + i * 0x9e3779b9) % bitCount);
                int word = idx >>> 6;
                long mask = 1L << (idx & 63);
                long before = bits[word];
                long after = before | mask;
                if (before != after) { bits[word] = after; anyNew = true; }
            }
            if (anyNew) itemCount++;
        }

        public boolean mightContain(Object value) {
            if (value == null) return true;
            int h = mix(value.hashCode());
            for (int i = 0; i < BLOOM_HASH_COUNT; i++) {
                int idx = (Math.abs(h + i * 0x9e3779b9) % bitCount);
                if ((bits[idx >>> 6] & (1L << (idx & 63))) == 0) return false;
            }
            return true;
        }

        public void clear() { Arrays.fill(bits, 0L); itemCount = 0; }
        public long  getItemCount() { return itemCount; }
        public double estimateFalsePositiveRate() {
            if (itemCount == 0) return 0.0;
            return Math.pow(1 - Math.exp(-(double) BLOOM_HASH_COUNT * itemCount / bitCount), BLOOM_HASH_COUNT);
        }

        private static int mix(int h) {
            h ^= h >>> 16;
            h *= 0x85ebca6b;
            h ^= h >>> 13;
            h *= 0xc2b2ae35;
            h ^= h >>> 16;
            return h;
        }

        void writeTo(DataOutputStream dos) throws IOException {
            dos.writeLong(itemCount);
            dos.writeInt(bitCount);
            dos.writeInt(bits.length);
            for (long w : bits) dos.writeLong(w);
        }
        static BloomFilter readFrom(DataInputStream dis) throws IOException {
            long  itemCount = dis.readLong();
            int   bitCount  = dis.readInt();
            int   len       = dis.readInt();
            BloomFilter bf  = new BloomFilter(Math.max(64, bitCount / BLOOM_BITS_PER_ELEMENT));
            for (int i = 0; i < len; i++) bf.bits[i] = dis.readLong();
            bf.itemCount = itemCount;
            return bf;
        }
    }*/
  /*  public static final class BloomFilter implements Serializable {
        // OPTIMIZATION: Use AtomicLongArray for thread-safe bit setting.
        private final AtomicLongArray bits;
        private final int bitCount;
        // OPTIMIZATION: Use AtomicLong for thread-safe item counting.
        private final AtomicLong itemCount;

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

        public long getItemCount() { return itemCount.get(); }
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
            h ^= h >>> 16; h *= 0x85ebca6b; h ^= h >>> 13; h *= 0xc2b2ae35; h ^= h >>> 16; return h;
        }
    }*/

    // ─────────────────────────── FastCodec ───────────────────────────






    // ─────────────────────────── 各列实现（保留原行为，修复缺陷） ───────────────────────────



    // ====================== 列工厂（静态）=====================
  protected   static Column createCol(byte type, boolean compressed) {
        switch (type) {
            case ColuCore.ColType.INT: return new IntColumn();
            case ColuCore.ColType.LONG: return new LongColumn();
            case ColuCore.ColType.DOUBLE: return new DoubleColumn();
            case ColuCore.ColType.DECIMAL: return new DecimalColumn();
            case ColuCore.ColType.STRING: return new StringColumn(compressed);
            case ColuCore.ColType.RLE_INT: return new RLEIntColumn();
            case ColuCore.ColType.RLE_LONG: return new RLELongColumn();
            default: return new ObjectColumn();
        }
    }

    // ====================== 核心字段（极简）=====================
    public final ColumnFamily columnFamily;
    protected final AtomicInteger rowCount = new AtomicInteger(0);
    protected long[] validBits;
    private volatile int bitWords; // Must be volatile
    // OPTIMIZATION: Upgraded to StampedLock for optimistic reads.
    protected final StampedLock globalLock = new StampedLock();
    protected final StripedReadWriteLock stripedLock = new StripedReadWriteLock(STRIPE_COUNT);
    private final Object[] validBitLocks = new Object[STRIPE_COUNT];
    private volatile boolean closed = false;
    public final boolean bloomEnabled;

    // ====================== Constructor (Unchanged) ======================
    public HyperColuTable(List<String> names, List<Byte> types, boolean enableBloom) {
        this.columnFamily = new ColumnFamily(names, types, enableBloom);
        this.bloomEnabled = enableBloom;
        this.bitWords = 16;
        this.validBits = new long[this.bitWords];
        for (int i = 0; i < validBitLocks.length; i++) {
            validBitLocks[i] = new Object();
        }
    }
    // ====================== 构造器（兼容原 API）=====================
    public HyperColuTable(List<String> names) { this(names, null, false); }

//    public HyperColuTable(List<String> names, List<Byte> types, boolean enableBloom) {
//        this.columnFamily = new ColumnFamily(names, types, enableBloom);
//        this.bloomEnabled = enableBloom;
//        this.validBits = new long[16];
//    }

    // ====================== 轻量快照（核心优化）=====================
    public TableSnapshot snapshot() {
        long lock = globalLock.readLock();
        try {
            return new TableSnapshot(this);
        } finally {
            globalLock.unlockRead(lock);
        }
    }

    // ====================== CRUD（保留全部原 API）=====================
    public void insertRow(List<Object> data) {
        ensureOpen();
        int n = columnFamily.size();
        if (data.size() != n) throw new IllegalArgumentException("列数不匹配");

        // OPTIMIZATION 1: Atomically pre-allocate row index, removing global write lock from the hot path.
        int r = rowCount.getAndIncrement();
        ensureTotalCapacity(r + 1); // This only locks globally if an expansion is needed.

        // Concurrently write data to the allocated row 'r'
        for (int c = 0; c < n; c++) {
            setCellValueInternal(r, c, data.get(c));
        }
        setValidBit(r, true);
    }

    private void setCellValueInternal(int row, int col, Object value) {
        // Use fine-grained striped lock for each column write.
        Lock sl = stripedLock.writeLock(col);
        sl.lock();
        try {
            columnFamily.set(col, row, value);
            // OPTIMIZATION 2: BloomFilter is now thread-safe and can be updated concurrently.
            if (bloomEnabled && columnFamily.getBloomFilter(col) != null) {
                columnFamily.getBloomFilter(col).add(value);
            }
        } finally {
            sl.unlock();
        }
    }

    private void ensureTotalCapacity(int neededRows) {
        // Fast path: check without lock. `bitWords` is volatile.
        if (neededRows <= bitWords * 64) {
            return;
        }
        // Slow path: acquire global write lock for expansion.
        long stamp = globalLock.writeLock();
        try {
            // Double-check after acquiring the lock.
            if (neededRows > bitWords * 64) {
                ensureBitWords(neededRows);
            }
        } finally {
            globalLock.unlockWrite(stamp);
        }
    }

//    public void insertRow(List<Object> data) {
//        globalLock.writeLock().lock();
//        try {
//            ensureOpen();
//            int n = columnFamily.size();
//            if (data.size() != n) throw new IllegalArgumentException("列数不匹配");
//            int r = rowCount.get();
//            columnFamily.ensureBitWords(r + 1);
//            for (int c = 0; c < n; c++) {
//                Object v = data.get(c);
//                columnFamily.append(c, v, r);
//                if (bloomEnabled && columnFamily.getBloomFilter(c) != null) {
//                    columnFamily.getBloomFilter(c).add(v);
//                }
//            }
//            setValidBit(r, true);
//            rowCount.incrementAndGet();
//        } finally {
//            globalLock.writeLock().unlock();
//        }
//    }

//    public Object getCell(int row, int col) {
//        globalLock.readLock().lock();
//        try {
//            Lock sl = stripedLock.readLock(col);
//            sl.lock();
//            try {
//                validateRow(row);
//                return columnFamily.get(col, row);
//            } finally { sl.unlock(); }
//        } finally { globalLock.readLock().unlock(); }
//    }
public Object getCell(int row, int col) {
    ensureOpen();
    // OPTIMIZATION 3: Attempt a non-locking optimistic read first.
    long stamp = globalLock.tryOptimisticRead();
    if (stamp != 0) {
        try {
            validateRow(row);
            Object value = columnFamily.get(col, row);
            // Check if a write happened during our read.
            if (globalLock.validate(stamp)) {
                return value;
            }
        } catch (IndexOutOfBoundsException e) {
            // A race with rowCount update might cause a temporary OOBE, fall through to safe read.
        }
    }

    // Fallback to pessimistic (but still concurrent) read lock.
    stamp = globalLock.readLock();
    try {
        Lock sl = stripedLock.readLock(col);
        sl.lock();
        try {
            validateRow(row);
            return columnFamily.get(col, row);
        } finally {
            sl.unlock();
        }
    } finally {
        globalLock.unlockRead(stamp);
    }
}

    public void setCell(int row, int col, Object value) {
        ensureOpen();
        long readLock = globalLock.readLock();
        try {
            Lock sl = stripedLock.writeLock(col);
            sl.lock();
            try {
                validateRow(row);
                columnFamily.set(col, row, value);
                if (bloomEnabled && columnFamily.getBloomFilter(col) != null) {
                    columnFamily.getBloomFilter(col).add(value);
                }
            } finally { sl.unlock(); }
        } finally { globalLock.unlockRead(readLock); }
    }

    public int getRowCount() { return rowCount.get(); }

    public void deleteRow(int row) {
        validateRow(row);
        setValidBit(row, false);
    }

    public int requireCol(String name) { Integer idx = columnFamily.colIndex.get(name); if (idx == null) throw new IllegalArgumentException("列不存在: " + name); return idx; }
    List<Integer> validRowIndices() {
        int rc = rowCount.get();
        List<Integer> list = new ArrayList<>(rc);
        for (int i = 0; i < rc; i++) if (isValid(i)) list.add(i);
        return list;
    }
    // compact / writeArrow / readArrow 委托给 Serializer（推荐）或保留原逻辑
    public void compact() {
        long writeLock = globalLock.writeLock();
        try {
            List<Integer> valid = validRowIndices();
            int newRc = valid.size();
            int cols = columnFamily.colNames.size();
            List<Column> newCols = new ArrayList<>(cols);
            List<long[]> newNullBits = new ArrayList<>(cols);
            for (int c = 0; c < cols; c++) {
                newCols.add(createCol(columnFamily.colTypeList.get(c), false));
                newNullBits.add(new long[(newRc >>> 6) + 2]);
            }
            for (int newR = 0; newR < newRc; newR++) {
                int oldR = valid.get(newR);
                for (int c = 0; c < cols; c++) {
                    boolean isNull = isNullBit(c, oldR);
                    Object v = isNull ? null : columnFamily.columns.get(c).get(oldR);
                    newCols.get(c).append(v);
                    if (isNull) setNullBitRaw(newNullBits.get(c), newR, true);
                }
            }
            int newBitWords = Math.max(16, (newRc >>> 6) + 2);
            long[] newValid = new long[newBitWords];
            for (int r = 0; r < newRc; r++) setValidBitRaw(newValid, r, true);
            columnFamily.columns.clear(); columnFamily.columns.addAll(newCols);
            columnFamily.colNullBits.clear(); columnFamily.colNullBits.addAll(newNullBits);
            this.validBits = newValid; this.bitWords = newBitWords; this.rowCount.set(newRc);
            if (bloomEnabled) {
                for (int c = 0; c < cols; c++) {
                    BloomFilter bf = new BloomFilter(Math.max(1024, newRc));
                    for (int r = 0; r < newRc; r++) {
                        Object v = newCols.get(c).get(r);
                        if (v != null) bf.add(v);
                    }
                    columnFamily.bloomFilters.set(c, bf);
                }
            }

        } finally { globalLock.unlockWrite(writeLock); }
    }
    // ====================== 位图辅助（私有）=====================
//     void ensureBitWords(int neededRows) {
//        columnFamily.ensureBitWords(neededRows);
//        int needed = (neededRows >>> 6) + 2;
//        if (needed <= bitWords) return;
//        int newSize = Math.max(needed, bitWords << 1);
//        validBits = Arrays.copyOf(validBits, newSize);
//        bitWords = newSize;
//    }
//
//    private void setValidBit(int row, boolean v) {
//        ensureBitWords(row + 1);
//        if (v) validBits[row >>> 6] |= (1L << (row & 63));
//        else validBits[row >>> 6] &= ~(1L << (row & 63));
//    }
     void ensureBitWords(int neededRows) {
        int currentCapacity = bitWords * 64;
        if (neededRows > currentCapacity) {
            // Grow by 1.5x, similar to ArrayList, to amortize expansion costs.
            int newCapacity = currentCapacity + (currentCapacity >> 1);
            if (newCapacity < neededRows) {
                newCapacity = neededRows;
            }
            int newBitWords = (newCapacity >>> 6) + 1;
            long[] newValid = new long[newBitWords];
            System.arraycopy(validBits, 0, newValid, 0, bitWords);
            this.validBits = newValid;
            this.bitWords = newBitWords;
            columnFamily.ensureBitWords(newCapacity);
        }
    }

    protected void setValidBit(int row, boolean v) {
        int word = row >>> 6;
        long mask = 1L << (row & 63);
        Object lock = validBitLocks[word % validBitLocks.length];
        synchronized (lock) {
            if (v) validBits[word] |= mask;
            else validBits[word] &= ~mask;
        }
    }
    public boolean isValid(int row) {
        return (validBits[row >>> 6] & (1L << (row & 63))) != 0;
    }

    boolean isNullBit(int col, int row) { return columnFamily.isNullBit(col, row); }

    private void validateRow(int row) {
        if (row < 0 || row >= rowCount.get()) throw new IndexOutOfBoundsException("行越界: " + row);
    }

    private void ensureOpen() { if (closed) throw new IllegalStateException("HyperColuTable 已关闭"); }

    // ====================== 迭代器 & Row（使用 Snapshot）=====================
    @Override
    public Iterator<jl.table.Row> iterator() {
        return new SnapshotIterator(snapshot());
    }



    // ====================== toTableString / printTable（使用 Snapshot）=====================
    public String toTableString() { return toTableString(100); }
    public String toTableString(int maxRows) {
        TableSnapshot snap = snapshot();

            if (snap.getRowCount() < 1 ) return "[Empty Table]\n";
            int cols =snap.getColumnNames().size();
            int[] widths = new int[cols];
            for (int c = 0; c < cols; c++) widths[c] = snap.getColumnNames().get(c).length();

            List<List<String>> data = new ArrayList<>();
            int shown = 0;
            for (int r = 0; r < snap.getRowCount() && shown < maxRows; r++) {
                if (!snap.isValid(r)) continue;
                List<String> row = new ArrayList<>(cols);
                for (int c = 0; c < cols; c++) {
                    Object v = snap.getCell(r, c);
                    String s = v == null ? "NULL" : v.toString();
                    row.add(s);
                    widths[c] = Math.max(widths[c], s.length());
                }
                data.add(row); shown++;
            }
            StringBuilder sb = new StringBuilder();
            String sep = buildSep(widths);
            sb.append(sep).append(buildRow(snap.getColumnNames(), widths)).append(sep);
            for (List<String> r : data) sb.append(buildRow(r, widths));
            sb.append(sep);
            int rem = snap.getRowCount() - shown;
            if (rem > 0) sb.append("... (").append(rem).append(" more rows)\n");
            return sb.toString();

    }
    private static String buildSep(int[] widths) {
        StringBuilder sb = new StringBuilder();
        for (int w : widths) { sb.append('+'); for(int i=0;i<w+2;i++) sb.append('-'); }
        return sb.append("+\n").toString();
    }
    private static String buildRow(List<String> vals, int[] widths) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < vals.size(); i++) {
            String v = vals.get(i); sb.append("| ").append(v);
            for (int j = v.length(); j < widths[i]; j++) sb.append(' ');
            sb.append(' ');
        }
        return sb.append("|\n").toString();
    }
    public void printTable() { System.out.println(toTableString()); }
    public void printTable(int t) { System.out.println(toTableString(t)); }

    @Override
    public void close() {
        long stamp = globalLock.writeLock();
        try {
            closed = true;
            // Clear resources if necessary
        } finally {
            globalLock.unlockWrite(stamp);
        }
    }

    // ====================== 静态辅助（供 Serializer 使用）=====================
    static void setValidBitRaw(long[] arr, int row, boolean v) {
        if (v) arr[row >>> 6] |= (1L << (row & 63));
        else arr[row >>> 6] &= ~(1L << (row & 63));
    }

    static void setNullBitRaw(long[] arr, int row, boolean isNull) {
        if (isNull) arr[row >>> 6] |= (1L << (row & 63));
        else arr[row >>> 6] &= ~(1L << (row & 63));
    }

    static void thisSetColumn(HyperColuTable table, int idx, Column col) {
        table.columnFamily.columns.set(idx, col);
    }

    // ====================== 多窗口函数 API（核心新功能） ======================
    public HyperColuTable  applyWindows(List<WindowSpec> specs) {
        return QueryEngine.applyWindows(this, specs);
    }

    // ====================== 便捷单窗口方法（向后兼容） ======================
    public HyperColuTable windowAnalytic(List<String> partitionCols, List<String> orderCols, int winFunc, String targetCol, String outColName, Map<String, Object> options) {
        List<WindowSpec> specs = Collections.singletonList(new WindowSpec(partitionCols, orderCols, winFunc, false, targetCol, outColName, options));
        return applyWindows(specs);
    }

    public HyperColuTable windowAggregate(List<String> partitionCols, List<String> orderCols, int aggFunc, String targetCol, String outColName) {
        List<WindowSpec> specs = Collections.singletonList(new WindowSpec(partitionCols, orderCols, aggFunc, true, targetCol, outColName, null));
        return applyWindows(specs);
    }
}