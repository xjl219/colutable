package jl.table.indexable;
import jl.table.BloomFilter;
import jl.table.Row;
import jl.table.TableSnapshot;
import   jl.table.indexable.IndexableColuTable.*;
import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;
import java.util.function.Predicate;
import java.util.zip.*;
public  final class IndexableQueryEngine {
        public static IndexableColuTable selectAsWithFilter(IndexableColuTable table, Predicate<Row> filter, String... expressions) {
            TableSnapshot snap = table.snapshot();
            Map<String, String> alias = parseAlias(expressions);
            List<String> orig = new ArrayList<>(alias.keySet());
            List<String> newNames = new ArrayList<>(alias.values());
            List<Byte> types = new ArrayList<>();
            for (String o : orig) types.add(table.columnFamily.colTypeList.get(table.requireCol(o)));
            IndexableColuTable out = new IndexableColuTable(newNames, types, table.bloomEnabled);
            for (int r = 0; r < snap.getRowCount(); r++) {
                if (!snap.isValid(r)) continue;
                Row row = new Row(snap, r);
                if (filter == null || filter.test(row)) {
                    List<Object> data = new ArrayList<>();
                    for (String o : orig) data.add(snap.getCell(r, o));
                    out.insertRow(data);
                }
            }
            return out;
        }

        private static Map<String, String> parseAlias(String... expressions) {
            Map<String, String> m = new LinkedHashMap<>();
            for (String e : expressions) {
                String[] p = e.split("\\s+as\\s+", 2);
                m.put(p[0].trim(), p.length == 2 ? p[1].trim() : p[0].trim());
            }
            return m;
        }

        // 过滤（Bloom + 前缀索引 + 二次 + 范围）
        public static IndexableColuTable filter(IndexableColuTable table, List<String> cols, List<Object> values, Predicate<Row> additional) {
            IndexManager im = table.indexManager;
            Index best = im.findBestPrefixIndex(cols);
            TableSnapshot snap = table.snapshot();
            IndexableColuTable out = new IndexableColuTable(snap.getColumnNames(), table.columnFamily.colTypeList, table.bloomEnabled);

            List<Integer> candidates = null;
            if (best != null && cols.size() == 1 && values.size() == 1) {
                // Bloom 快速拒绝
                BloomFilter bf = table.columnFamily.bloomFilters.get(table.requireCol(cols.get(0)));
                if (bf != null && !bf.mightContain(values.get(0))) return out;
                List<Object> subList = new ArrayList<>(values.subList(0, best.columns.size()));
                candidates = im.lookupPrefix(best, subList);
            } else if (best != null) {
                List<Object> subList = new ArrayList<>(cols.subList(0, best.columns.size()));
                candidates = im.lookupPrefix(best,subList);
            }

            if (candidates != null) {
                for (int r : candidates) {
                    if (!snap.isValid(r)) continue;
                    Row row = new Row(snap, r);
                    boolean match = true;
                    for (int i = best.columns.size(); i < cols.size(); i++) {
                        if (!Objects.equals(snap.getCell(r, cols.get(i)), values.get(i))) { match = false; break; }
                    }
                    if (match && (additional == null || additional.test(row))) {
                        List<Object> data = new ArrayList<>();
                        for (String c : snap.getColumnNames()) data.add(snap.getCell(r, c));
                        out.insertRow(data);
                    }
                }
            } else {
                // 全扫描
                for (int r = 0; r < snap.getRowCount(); r++) {
                    if (!snap.isValid(r)) continue;
                    Row row = new Row(snap, r);
                    boolean match = true;
                    for (int i = 0; i < cols.size(); i++) {
                        if (!Objects.equals(snap.getCell(r, cols.get(i)), values.get(i))) { match = false; break; }
                    }
                    if (match && (additional == null || additional.test(row))) {
                        List<Object> data = new ArrayList<>();
                        for (String c : snap.getColumnNames()) data.add(snap.getCell(r, c));
                        out.insertRow(data);
                    }
                }
            }
            return out;
        }

        // 范围查询
        public static IndexableColuTable rangeFilter(IndexableColuTable table, String col, Object lower, boolean li, Object upper, boolean ui) {
            IndexManager im = table.indexManager;
            Index idx = im.findBestPrefixIndex(Collections.singletonList(col));
            TableSnapshot snap = table.snapshot();
            IndexableColuTable out = new IndexableColuTable(snap.getColumnNames(), table.columnFamily.colTypeList, table.bloomEnabled);
            List<Integer> hits = im.rangeLookup(idx, lower, li, upper, ui);
            if (hits != null) {
                for (int r : hits) {
                    if (snap.isValid(r)) {
                        List<Object> data = new ArrayList<>();
                        for (String c : snap.getColumnNames()) data.add(snap.getCell(r, c));
                        out.insertRow(data);
                    }
                }
            } else {
                // 回退全扫描
                for (int r = 0; r < snap.getRowCount(); r++) {
                    if (!snap.isValid(r)) continue;
                    Object v = snap.getCell(r, col);
                    if (v instanceof Comparable) {
                        Comparable cv = (Comparable) v;
                        if ((li ? cv.compareTo(lower) >= 0 : cv.compareTo(lower) > 0) &&
                            (ui ? cv.compareTo(upper) <= 0 : cv.compareTo(upper) < 0)) {
                            List<Object> data = new ArrayList<>();
                            for (String c : snap.getColumnNames()) data.add(snap.getCell(r, c));
                            out.insertRow(data);
                        }
                    }
                }
            }
            return out;
        }
    }