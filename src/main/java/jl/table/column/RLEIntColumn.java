package jl.table.column;

import jl.table.ColuCore;
import jl.table.Column;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentMap;
import jl.table.ColuCore.ColType.*;
public final class RLEIntColumn implements Column {
        private int[]  runValues;
        private int[]  runLengths;
        private int[]  runStarts;
        private int    runCount;
        private int    totalSize;
        private static final int INIT = 256;

        public RLEIntColumn() {
            runValues  = new int[INIT];
            runLengths = new int[INIT];
            runStarts  = new int[INIT];
            runCount   = 0;
            totalSize  = 0;
        }

        static RLEIntColumn from(IntColumn src) {
            RLEIntColumn rle = new RLEIntColumn();
            for (int i = 0; i < src.size(); i++) rle.append(src.get(i));
            return rle;
        }

        @Override public void append(Object v) {
            int val = v == null ? 0 : ((Number) v).intValue();
            if (runCount > 0 && runValues[runCount-1] == val) {
                runLengths[runCount-1]++;
            } else {
                ensureRunCapacity();
                runStarts[runCount]  = totalSize;
                runValues[runCount]  = val;
                runLengths[runCount] = 1;
                runCount++;
            }
            totalSize++;
        }

        @Override public Object get(int i) { return getRaw(i); }

        public int getRaw(int i) {
            int lo = 0, hi = runCount - 1;
            while (lo < hi) {
                int mid = (lo + hi + 1) >>> 1;
                if (runStarts[mid] <= i) lo = mid; else hi = mid - 1;
            }
            return runValues[lo];
        }

        @Override public void set(int i, Object v) {
            throw new UnsupportedOperationException("RLEIntColumn 不支持随机写。请先 compact 或使用 IntColumn。");
        }

        @Override public int size() { return totalSize; }

        @Override public RLEIntColumn copy() {
            RLEIntColumn c = new RLEIntColumn();
            c.runValues  = Arrays.copyOf(runValues,  runCount);
            c.runLengths = Arrays.copyOf(runLengths, runCount);
            c.runStarts  = Arrays.copyOf(runStarts,  runCount);
            c.runCount   = runCount;
            c.totalSize  = totalSize;
            return c;
        }

        @Override public byte type() { return ColuCore.ColType.RLE_INT; }

        @Override public double compressionRatio() {
            if (runCount == 0 || totalSize == 0) return 0.0;
            return 1.0 - (double) runCount / totalSize;
        }

        public int getRunCount()   { return runCount; }
        public int getTotalSize()  { return totalSize; }

        private void ensureRunCapacity() {
            if (runCount == runValues.length) {
                int newCap = runValues.length * 2;
                runValues  = Arrays.copyOf(runValues,  newCap);
                runLengths = Arrays.copyOf(runLengths, newCap);
                runStarts  = Arrays.copyOf(runStarts,  newCap);
            }
        }

        public long sum() {
            long s = 0;
            for (int i = 0; i < runCount; i++) s += (long) runValues[i] * runLengths[i];
            return s;
        }
    }