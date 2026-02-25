package jl.table.column;

import jl.table.ColuCore;
import jl.table.Column;

import java.util.Arrays;

public final class RLELongColumn implements Column {
    private long[] runValues;
    private int[] runLengths;
    private int[] runStarts;
    private int runCount;
    private int totalSize;
    private static final int INIT = 256;

    public RLELongColumn() {
        runValues = new long[INIT];
        runLengths = new int[INIT];
        runStarts = new int[INIT];
    }

    static RLELongColumn from(LongColumn src) {
        RLELongColumn rle = new RLELongColumn();
        for (int i = 0; i < src.size(); i++) rle.append(src.get(i));
        return rle;
    }

    @Override
    public void append(Object v) {
        long val = v == null ? 0L : ((Number) v).longValue();
        if (runCount > 0 && runValues[runCount - 1] == val) {
            runLengths[runCount - 1]++;
        } else {
            ensureCap();
            runStarts[runCount] = totalSize;
            runValues[runCount] = val;
            runLengths[runCount] = 1;
            runCount++;
        }
        totalSize++;
    }

    @Override
    public Object get(int i) {
        return getRaw(i);
    }

    public long getRaw(int i) {
        int lo = 0, hi = runCount - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (runStarts[mid] <= i) lo = mid;
            else hi = mid - 1;
        }
        return runValues[lo];
    }

    @Override
    public void set(int i, Object v) {
        throw new UnsupportedOperationException("RLELongColumn 不支持随机写");
    }

    @Override
    public int size() {
        return totalSize;
    }

    @Override
    public byte type() {
        return ColuCore.ColType.RLE_LONG;
    }

    @Override
    public RLELongColumn copy() {
        RLELongColumn c = new RLELongColumn();
        c.runValues = Arrays.copyOf(runValues, runCount);
        c.runLengths = Arrays.copyOf(runLengths, runCount);
        c.runStarts = Arrays.copyOf(runStarts, runCount);
        c.runCount = runCount;
        c.totalSize = totalSize;
        return c;
    }

    private void ensureCap() {
        if (runCount == runValues.length) {
            int n = runValues.length * 2;
            runValues = Arrays.copyOf(runValues, n);
            runLengths = Arrays.copyOf(runLengths, n);
            runStarts = Arrays.copyOf(runStarts, n);
        }
    }
}