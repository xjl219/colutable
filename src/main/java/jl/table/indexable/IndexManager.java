package jl.table.indexable;
import jl.table.ColumnFamily;
import jl.table.TableSnapshot;
import jl.table.TupleKey;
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
// ====================== IndexManager（异步更新） ======================
   public final class IndexManager {
        private final IndexableColuTable table;
        private final List<Index> indexes = new ArrayList<>();
        private final ExecutorService asyncUpdater = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "IndexUpdater");
            t.setDaemon(true);
            return t;
        });

        IndexManager(IndexableColuTable t) { this.table = t; }

        void createIndex(ColumnFamily cf, String... colNames) {
            List<String> cols = Arrays.asList(colNames);
            Index idx = new Index(cf, cols);
            rebuildIndex(idx);
            indexes.add(idx);
        }

        void rebuildIndex(Index idx) {
            TableSnapshot snap = table.snapshot();
            int size = snap.getColumnNames().size();
            int[] cidx = new int[idx.columns.size()];
            for (int i = 0; i < cidx.length; i++) cidx[i] = table.requireCol(idx.columns.get(i));
            for (int r = 0; r < snap.getRowCount(); r++) {
                if (!snap.isValid(r)) continue;
                Object[] vals = new Object[size];
                for (int i = 0; i < size; i++) vals[i] =  snap.getCell(r, i);
                idx.add(r, new TupleKey(vals));
            }
        }

        public void rebuildAllIndexes() {
            for (Index idx : indexes) {
                rebuildIndex(idx);
            }
        }
        void asyncAdd(int row, TupleKey key) {
            asyncUpdater.submit(() -> {
                for (Index idx : indexes) {
//                    Object[] vals = new Object[idx.columns.size()];
//                    for (int i = 0; i < vals.length; i++) vals[i] = key.get(i);
                    idx.add(row, key);
                }
            });
        }

        void asyncRemove(int row) {
            asyncUpdater.submit(() -> {
                for (Index idx : indexes) {
                    for (BitSet bs : idx.data.values()) bs.clear(row);
                }
            });
        }

        Index findBestPrefixIndex(List<String> queryCols) {
            if (queryCols.isEmpty()) return null;
            Index best = null;
            int max = 0;
            for (Index idx : indexes) {
                int m = 0;
                for (int i = 0; i < Math.min(queryCols.size(), idx.columns.size()); i++) {
                    if (!idx.columns.get(i).equals(queryCols.get(i))) break;
                    m++;
                }
                if (m > max) {
                    max = m;
                    best = idx;
                }
            }
            return best;
        }

        List<Integer> lookupPrefix(Index idx, List<Object> prefixValues) {
            if (idx == null) return null;
            return idx.lookupPrefix(new TupleKey(prefixValues.toArray()));
        }

        List<Integer> rangeLookup(Index idx, Object lower, boolean li, Object upper, boolean ui) {
            if (idx == null) return null;
            return idx.rangeLookup(lower, li, upper, ui);
        }
        public void close(){
            asyncUpdater.shutdown();
        }
    }