package jl.table;

import java.util.*;
import java.util.stream.Collectors;

import  jl.table.HyperColuTable.*;
import jl.table.ColuCore.*;
public final class QueryEngine {

    // ====================== groupBy（完整，使用 TupleKey + Snapshot）=====================
    public static HyperColuTable groupBy(HyperColuTable table,
                                         List<String> groupCols,
                                         List<BinTuple> aggSpecs,
                                         List<String> outputColNames) {
        if (groupCols == null || groupCols.isEmpty()) throw new IllegalArgumentException("groupCols 不能为空");
        if (aggSpecs == null || aggSpecs.isEmpty()) throw new IllegalArgumentException("aggSpecs 不能为空");

        TableSnapshot snap = table.snapshot();   // 立即释放全局读锁

        int[] gIdx = new int[groupCols.size()];
        for (int i = 0; i < gIdx.length; i++) gIdx[i] = snap.requireCol(groupCols.get(i));

        List<String> aggCols =aggSpecs.stream().map(BinTuple::getkey).collect(Collectors.toList());
        int m = aggCols.size();
        int[] aIdx = new int[m];
        int[] aFunc = new int[m];
        for (BinTuple aggSpec : aggSpecs) {

        }
        for (int i = 0; i < m; i++) {
            aIdx[i] = snap.requireCol(aggCols.get(i));
            aFunc[i] = aggSpecs.get(i).getvalue();
        }

        // HLL 寄存器（APPROX_COUNT_DISTINCT）
        final int HLL_REGS = 1024;
        Map<TupleKey, Object[]> map = new LinkedHashMap<>();

        for (int r = 0; r < snap.getRowCount(); r++) {
            if (!snap.isValid(r)) continue;

            Object[] keyVals = new Object[gIdx.length];
            for (int i = 0; i < gIdx.length; i++) {
                int ci = gIdx[i];
                keyVals[i] = snap.isNull(ci, r) ? null : snap.getCell(r, ci);
            }
            TupleKey key = new TupleKey(keyVals);

            Object[] state = map.get(key);
            if (state == null) {
                state = new Object[m * 8];
                map.put(key, state);
            }

            for (int i = 0; i < m; i++) {
                int func = aFunc[i];
                int col = aIdx[i];
                Object val = snap.isNull(col, r) ? null : snap.getCell(r, col);
                int base = i * 8;

                switch (func) {
                    case AggFunc.COUNT:
                        state[base] = ((Long) state[base] == null ? 1L : (Long) state[base] + 1L);
                        break;
                    case AggFunc.SUM:
                    case AggFunc.AVG:
                        if (val instanceof Number) {
                            double v = ((Number) val).doubleValue();
                            Double s = (Double) state[base + 1];
                            state[base + 1] = (s == null ? v : s + v);
                            state[base] = ((Long) state[base] == null ? 1L : (Long) state[base] + 1L);
                        }
                        break;
                    case AggFunc.MIN:
                        if (val != null) {
                            Comparable cur = (Comparable) state[base + 3];
                            if (cur == null || cur.compareTo(val) > 0) state[base + 3] = val;
                        }
                        break;
                    case AggFunc.MAX:
                        if (val != null) {
                            Comparable cur = (Comparable) state[base + 4];
                            if (cur == null || cur.compareTo(val) < 0) state[base + 4] = val;
                        }
                        break;
                    case AggFunc.STDDEV:
                    case AggFunc.VARIANCE:
                        if (val instanceof Number) {
                            double dv = ((Number) val).doubleValue();
                            Double sum = (Double) state[base + 1];
                            Double sumsq = (Double) state[base + 2];
                            long cnt = state[base] == null ? 0L : (Long) state[base];
                            state[base + 1] = sum == null ? dv : sum + dv;
                            state[base + 2] = sumsq == null ? dv * dv : sumsq + dv * dv;
                            state[base] = cnt + 1;
                        }
                        break;
                    case AggFunc.APPROX_COUNT_DISTINCT:
                        byte[] regs = (byte[]) state[base + 7];
                        if (regs == null) {
                            regs = new byte[HLL_REGS];
                            state[base + 7] = regs;
                        }
                        if (val != null) {
                            int h = val.hashCode();
                            int idx = (h & 0x7FFFFFFF) % HLL_REGS;
                            int lead = Integer.numberOfLeadingZeros(h) + 1;
                            if (lead > regs[idx]) regs[idx] = (byte) lead;
                        }
                        break;
                    case AggFunc.LISTAGG:
                        StringBuilder sb = (StringBuilder) state[base + 5];
                        if (sb == null) { sb = new StringBuilder(); state[base + 5] = sb; }
                        if (val != null) {
                            if (sb.length() > 0) sb.append(',');
                            sb.append(val);
                        }
                        break;
                    case AggFunc.ARRAY_AGG:
                        List<Object> al = (List<Object>) state[base + 6];
                        if (al == null) { al = new ArrayList<>(); state[base + 6] = al; }
                        al.add(val);
                        break;
                }
            }
        }

        // 构建输出表
        List<String> outNames = new ArrayList<>(outputColNames);
        List<Byte> outTypes = new ArrayList<>();
        for (String g : groupCols) outTypes.add(table.columnFamily.colTypeList.get(table.requireCol(g))); // 原表类型
        for (int i = 0; i < m; i++) {
            switch (aFunc[i]) {
                case AggFunc.COUNT:
                case AggFunc.APPROX_COUNT_DISTINCT: outTypes.add(ColType.LONG); break;
                case AggFunc.SUM:
                case AggFunc.AVG:
                case AggFunc.STDDEV:
                case AggFunc.VARIANCE: outTypes.add(ColType.DOUBLE); break;
                case AggFunc.MIN:
                case AggFunc.MAX: outTypes.add(table.columnFamily.colTypeList.get(aIdx[i])); break;
                case AggFunc.LISTAGG: outTypes.add(ColType.STRING); break;
                case AggFunc.ARRAY_AGG: outTypes.add(ColType.OBJECT); break;
                default: outTypes.add(ColType.OBJECT);
            }
        }

        HyperColuTable out = new HyperColuTable(outNames, outTypes, false);

        for (Map.Entry<TupleKey, Object[]> e : map.entrySet()) {
            List<Object> row = new ArrayList<>();
            TupleKey k = e.getKey();
            for (int i = 0; i < k.size(); i++) row.add(k.get(i));

            Object[] st = e.getValue();
            for (int i = 0; i < m; i++) {
                int func = aFunc[i];
                int base = i * 8;
                Object v = null;
                switch (func) {
                    case AggFunc.COUNT:
                        v = st[base] == null ? 0L : st[base];
                        break;
                    case AggFunc.SUM:
                        v = st[base + 1] == null ? 0.0 : st[base + 1];
                        break;
                    case AggFunc.AVG:
                        Long cnt = (Long) st[base];
                        Double sum = (Double) st[base + 1];
                        v = (cnt == null || cnt == 0) ? null : (sum / cnt);
                        break;
                    case AggFunc.MIN: v = st[base + 3]; break;
                    case AggFunc.MAX: v = st[base + 4]; break;
                    case AggFunc.STDDEV: // 同原代码计算
                        Long c = (Long) st[base];
                        Double s = (Double) st[base + 1];
                        Double sq = (Double) st[base + 2];
                        if (c != null && c >= 2) {
                            double var = (sq - s * s / c) / (c - 1);
                            v = Math.sqrt(Math.max(0.0, var));
                        }
                        break;
                    case AggFunc.VARIANCE:
                        // 同上，省略重复
                        Long cv = (Long) st[base];
                        Double sv = (Double) st[base + 1];
                        Double sqv = (Double) st[base + 2];
                        if (cv != null && cv >= 2) {
                            double var = (sqv - sv * sv / cv) / (cv - 1);
                            v = Math.max(0.0, var);
                        }
                        break;
                    case AggFunc.APPROX_COUNT_DISTINCT:
                        byte[] regs = (byte[]) st[base + 7];
                        if (regs == null) v = 0L;
                        else {
                            double sumInv = 0.0;
                            for (byte b : regs) sumInv += Math.pow(2.0, -b);
                            double alpha = 0.7213 / (1 + 1.079 / HLL_REGS);
                            v = (long) Math.round(alpha * HLL_REGS * HLL_REGS / sumInv);
                        }
                        break;
                    case AggFunc.LISTAGG:
                        v = ((StringBuilder) st[base + 5]) == null ? null : ((StringBuilder) st[base + 5]).toString();
                        break;
                    case AggFunc.ARRAY_AGG:
                        v = st[base + 6];
                        break;
                }
                row.add(v);
            }
            out.insertRow(row);
        }
        return out;
    }

    // ====================== join（完整，使用 TupleKey + Snapshot）=====================
    public static HyperColuTable join(HyperColuTable left, HyperColuTable right,
                                      List<String> leftKeys, List<String> rightKeys,
                                      int joinType,
                                      List<String> leftSelect, List<String> rightSelect,
                                      String rightSuffix) {
        if (leftKeys.size() != rightKeys.size()) throw new IllegalArgumentException("key count mismatch");

        TableSnapshot lSnap = left.snapshot();
        TableSnapshot rSnap = right.snapshot();

        List<String> lSel = leftSelect == null ? new ArrayList<>(left.columnFamily.colNames) : new ArrayList<>(leftSelect);
        List<String> rSel = rightSelect == null ? new ArrayList<>(right.columnFamily.colNames) : new ArrayList<>(rightSelect);

        // 重命名冲突列
        Set<String> lSet = new HashSet<>(lSel);
        List<String> rSelRenamed = new ArrayList<>();
        for (String c : rSel) {
            rSelRenamed.add(lSet.contains(c) ? c + (rightSuffix == null ? "_r" : rightSuffix) : c);
        }

        List<String> outNames = new ArrayList<>(lSel);
        outNames.addAll(rSelRenamed);
        List<Byte> outTypes = new ArrayList<>();
        for (String c : lSel) outTypes.add(left.columnFamily.colTypeList.get(left.requireCol(c)));
        for (String c : rSel) outTypes.add(right.columnFamily.colTypeList.get(right.requireCol(c)));

        HyperColuTable out = new HyperColuTable(outNames, outTypes, false);

        if (joinType == JoinType.CROSS) {
            // 交叉连接（简单双循环）
            for (int i = 0; i < lSnap.getRowCount(); i++) {
                if (!lSnap.isValid(i)) continue;
                for (int j = 0; j < rSnap.getRowCount(); j++) {
                    if (!rSnap.isValid(j)) continue;
                    List<Object> row = new ArrayList<>();
                    for (String c : lSel) row.add(lSnap.getCell(i, lSnap.requireCol(c)));
                    for (String c : rSel) row.add(rSnap.getCell(j, rSnap.requireCol(c)));
                    out.insertRow(row);
                }
            }
            return out;
        }

        // 哈希表（右表）
        Map<TupleKey, List<Integer>> hash = new HashMap<>();
        int[] rKeyIdx = new int[rightKeys.size()];
        for (int i = 0; i < rKeyIdx.length; i++) rKeyIdx[i] = rSnap.requireCol(rightKeys.get(i));

        for (int r = 0; r < rSnap.getRowCount(); r++) {
            if (!rSnap.isValid(r)) continue;
            Object[] keyVals = new Object[rKeyIdx.length];
            for (int i = 0; i < rKeyIdx.length; i++) {
                keyVals[i] = rSnap.isNull(rKeyIdx[i], r) ? null : rSnap.getCell(r, rKeyIdx[i]);
            }
            TupleKey key = new TupleKey(keyVals);
            hash.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
        }

        int[] lKeyIdx = new int[leftKeys.size()];
        for (int i = 0; i < lKeyIdx.length; i++) lKeyIdx[i] = lSnap.requireCol(leftKeys.get(i));

        BitSet matchedRight = new BitSet(rSnap.getRowCount());

        // 左表扫描
        for (int l = 0; l < lSnap.getRowCount(); l++) {
            if (!lSnap.isValid(l)) continue;

            Object[] keyVals = new Object[lKeyIdx.length];
            for (int i = 0; i < lKeyIdx.length; i++) {
                keyVals[i] = lSnap.isNull(lKeyIdx[i], l) ? null : lSnap.getCell(l, lKeyIdx[i]);
            }
            TupleKey key = new TupleKey(keyVals);

            List<Integer> matches = hash.get(key);
            if (matches != null && !matches.isEmpty()) {
                for (int rIdx : matches) {
                    if (!rSnap.isValid(rIdx)) continue;
                    matchedRight.set(rIdx);

                    if (joinType == JoinType.SEMI) {
                        List<Object> row = new ArrayList<>();
                        for (String c : lSel) row.add(lSnap.getCell(l, lSnap.requireCol(c)));
                        out.insertRow(row);
                        break;
                    } else if (joinType == JoinType.ANTI) {
                        break;
                    } else {
                        List<Object> row = new ArrayList<>();
                        for (String c : lSel) row.add(lSnap.getCell(l, lSnap.requireCol(c)));
                        for (String c : rSel) row.add(rSnap.getCell(rIdx, rSnap.requireCol(c)));
                        out.insertRow(row);
                    }
                }
            } else if (joinType == JoinType.LEFT || joinType == JoinType.FULL || joinType == JoinType.ANTI) {
                List<Object> row = new ArrayList<>();
                for (String c : lSel) row.add(lSnap.getCell(l, lSnap.requireCol(c)));
                for (int i = 0; i < rSel.size(); i++) row.add(null);
                out.insertRow(row);
            }
        }

        // 右表未匹配（RIGHT / FULL）
        if (joinType == JoinType.RIGHT || joinType == JoinType.FULL) {
            for (int r = 0; r < rSnap.getRowCount(); r++) {
                if (!rSnap.isValid(r) || matchedRight.get(r)) continue;
                List<Object> row = new ArrayList<>(Collections.nCopies(lSel.size(), null));
                for (String c : rSel) row.add(rSnap.getCell(r, rSnap.requireCol(c)));
                out.insertRow(row);
            }
        }

        return out;
    }
    public static HyperColuTable applyWindows(HyperColuTable table, List<WindowSpec> specs) {
        if (specs == null || specs.isEmpty()) return table;

        TableSnapshot snap = table.snapshot();
        List<String> outNames = new ArrayList<>(snap.getColumnNames());
        List<Byte> outTypes = new ArrayList<>(table.columnFamily.colTypeList);
        for (WindowSpec s : specs) {
            outNames.add(s.outColName);
            outTypes.add(getOutputType(s.func, s.isAggregate));
        }

        HyperColuTable result = new HyperColuTable(outNames, outTypes, table.bloomEnabled);

        // 为每个 spec 预计算所有行的窗口值
        List<Map<Integer, Object>> windowValues = new ArrayList<>();
        for (WindowSpec spec : specs) {
            Map<Integer, Object> map = computeWindowForSpec(snap, spec);
            windowValues.add(map);
        }

        // 一次性构建最终行
        for (int r = 0; r < snap.getRowCount(); r++) {
            if (!snap.isValid(r)) continue;
            List<Object> row = new ArrayList<>();
            for (int c = 0; c < snap.getColumnNames().size(); c++) {
                row.add(snap.getCell(r, c));
            }
            for (Map<Integer, Object> m : windowValues) {
                row.add(m.getOrDefault(r, null));
            }
            result.insertRow(row);
        }
        return result;
    }

    private static Map<Integer, Object> computeWindowForSpec(TableSnapshot snap, WindowSpec spec) {
        Map<Integer, Object> result = new HashMap<>();
        int[] pIdx = toIndices(snap, spec.partitionCols);
        int[] oIdx = toIndices(snap, spec.orderCols);
        int tIdx = spec.targetCol == null ? -1 : snap.source.requireCol(spec.targetCol);

        Map<TupleKey, List<Integer>> parts = new LinkedHashMap<>();
        for (int r = 0; r < snap.getRowCount(); r++) {
            if (!snap.isValid(r)) continue;
            TupleKey key = buildKey(snap, pIdx, r);
            parts.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
        }

        for (List<Integer> partRows : parts.values()) {
            if (oIdx.length > 0) partRows.sort((a, b) -> compareRows(snap, oIdx, a, b));
            int size = partRows.size();

            Object running = null;
            long count = 0;

            for (int i = 0; i < size; i++) {
                int r = partRows.get(i);
                Object val;
                if (spec.isAggregate) {
                    Object cell = (tIdx >= 0) ? snap.getCell(r, tIdx) : null;
                    count++;
                    running = updateAggregate(running, cell, spec.func, count);
                    val = running;
                } else {
                    val = computeAnalytic(snap, spec.func, partRows, i, tIdx, spec.options);
                }
                result.put(r, val);
            }
        }
        return result;
    }

    private static byte getOutputType(int func, boolean isAgg) {
        if (isAgg) {
            switch (func) {
                case AggFunc.COUNT: case AggFunc.APPROX_COUNT_DISTINCT: return ColType.LONG;
                case AggFunc.SUM: case AggFunc.AVG: case AggFunc.STDDEV: case AggFunc.VARIANCE: return ColType.DOUBLE;
                default: return ColType.OBJECT;
            }
        }
        return (func == WinFunc.ROW_NUMBER || func == WinFunc.RANK || func == WinFunc.DENSE_RANK || func == WinFunc.NTILE) ? ColType.LONG :
                (func == WinFunc.PERCENT_RANK || func == WinFunc.CUME_DIST) ? ColType.DOUBLE : ColType.OBJECT;
    }

    private static Object updateAggregate(Object running, Object val, int agg, long count) {
        if (val == null) return running;
        switch (agg) {
            case AggFunc.SUM: case AggFunc.AVG:
                double d = ((Number) val).doubleValue();
                return running == null ? d : ((Double) running) + d;
            case AggFunc.COUNT: return (running == null ? 0L : (Long) running) + 1;
            case AggFunc.MIN:
                return running == null || ((Comparable) running).compareTo(val) > 0 ? val : running;
            case AggFunc.MAX:
                return running == null || ((Comparable) running).compareTo(val) < 0 ? val : running;
            default: return running;
        }
    }

    private static Object computeAnalytic(TableSnapshot snap, int func, List<Integer> part, int pos, int tIdx, Map<String, Object> options) {
        int size = part.size();
        switch (func) {
            case WinFunc.ROW_NUMBER: return (long)(pos + 1);
            case WinFunc.RANK:
                long rank = 1;
                for (int j = 1; j <= pos; j++) if (!equalOrder(snap, part.get(j-1), part.get(j))) rank = j + 1;
                return rank;
            case WinFunc.DENSE_RANK:
                long dense = 1;
                for (int j = 1; j <= pos; j++) if (!equalOrder(snap, part.get(j-1), part.get(j))) dense++;
                return dense;
            case WinFunc.NTILE:
                int buckets = options != null && options.get("buckets") instanceof Number ? ((Number)options.get("buckets")).intValue() : 1;
                return (long) Math.max(1, (pos * buckets / size) + 1);
            case WinFunc.PERCENT_RANK:
                if (size == 1) return 0.0;
                long rnk = 1;
                for (int j = 1; j <= pos; j++) if (!equalOrder(snap, part.get(j-1), part.get(j))) rnk = j + 1;
                return (double)(rnk - 1) / (size - 1);
            case WinFunc.CUME_DIST:
                int le = 0;
                for (int j = 0; j < size; j++) if (compareRows(snap, new int[0], part.get(j), part.get(pos)) <= 0) le++;
                return (double) le / size;
            case WinFunc.LAG: case WinFunc.LEAD:
                int offset = options != null && options.get("offset") instanceof Number ? ((Number)options.get("offset")).intValue() : 1;
                int tp = (func == WinFunc.LAG) ? pos - offset : pos + offset;
                return (tp >= 0 && tp < size && tIdx >= 0) ? snap.getCell(part.get(tp), tIdx) : null;
            case WinFunc.FIRST_VALUE: return tIdx >= 0 ? snap.getCell(part.get(0), tIdx) : null;
            case WinFunc.LAST_VALUE: return tIdx >= 0 ? snap.getCell(part.get(size-1), tIdx) : null;
            case WinFunc.NTH_VALUE:
                int n = options != null && options.get("n") instanceof Number ? ((Number)options.get("n")).intValue() : 1;
                return (n >= 1 && n <= size && tIdx >= 0) ? snap.getCell(part.get(n-1), tIdx) : null;
            default: return null;
        }
    }

    private static boolean equalOrder(TableSnapshot snap, int a, int b) { return a == b; }
    private static int[] toIndices(TableSnapshot snap, List<String> cols) {
        if (cols == null || cols.isEmpty()) return new int[0];
        int[] idx = new int[cols.size()];
        for (int i = 0; i < cols.size(); i++) idx[i] = snap.source.requireCol(cols.get(i));
        return idx;
    }
    private static TupleKey buildKey(TableSnapshot snap, int[] idx, int r) {
        Object[] v = new Object[idx.length];
        for (int i = 0; i < idx.length; i++) v[i] = snap.isNull(idx[i], r) ? null : snap.getCell(r, idx[i]);
        return new TupleKey(v);
    }
    private static int compareRows(TableSnapshot snap, int[] oIdx, int a, int b) {
        for (int ci : oIdx) {
            Object va = snap.isNull(ci, a) ? null : snap.getCell(a, ci);
            Object vb = snap.isNull(ci, b) ? null : snap.getCell(b, ci);
            int cmp = compareValues(va, vb);
            if (cmp != 0) return cmp;
        }
        return Integer.compare(a, b);
    }
    private static int compareValues(Object a, Object b) {
        if (a == null && b == null) return 0;
        if (a == null) return -1;
        if (b == null) return 1;
        if (a instanceof Comparable && b instanceof Comparable) return ((Comparable)a).compareTo(b);
        return a.toString().compareTo(b.toString());
    }
}