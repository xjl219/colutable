package jl.table.indexable;
import jl.table.ColumnFamily;
import jl.table.TupleKey;

import java.util.*;
import java.util.concurrent.locks.StampedLock;
import java.util.stream.Collectors;

// ====================== Index（支持范围查询） ======================
   public final class Index {
        final List<String> columns;
    final  List<Integer> indexList;
    final StampedLock globalLock = new StampedLock();
        final TreeMap<TupleKey, BitSet> data = new TreeMap<>((a, b) -> {
            int min = Math.min(a.size(), b.size());
            for (int i = 0; i < min; i++) {
                int cmp = compare(a.get(i), b.get(i));
                if (cmp != 0) return cmp;
            }
            return Integer.compare(a.size(), b.size());
        });

        Index(ColumnFamily cf, List<String> cols) {
            this.columns = Collections.unmodifiableList(new ArrayList<>(cols));
            indexList = columns.stream().map(cf::getColumnIndex).collect(Collectors.toList());
        }

        void add(int row, TupleKey key) {
            long writeLock = globalLock.writeLock();
            try {

                TupleKey indexKey = new TupleKey(indexList.stream().map(i -> key.get(i)).toArray());
                data.computeIfAbsent(indexKey, k -> new BitSet()).set(row);
            }finally {
                globalLock.unlockWrite(writeLock);

            }
        }

        List<Integer> lookupPrefix(TupleKey prefix) {
            List<Integer> result = new ArrayList<>();
                long readLock = globalLock.readLock();
                try {
                    for (Map.Entry<TupleKey, BitSet> e : data.tailMap(prefix).entrySet()) {
                        if (!isPrefixMatch(prefix, e.getKey())) break;
                        BitSet bs = e.getValue();
                        for (int i = bs.nextSetBit(0); i >= 0; i = bs.nextSetBit(i + 1)) result.add(i);
                    }
                }finally {
                    globalLock.unlockRead(readLock);
                }
            return result;
        }

        // 范围查询（单列 numeric 优化）
        List<Integer> rangeLookup(Object lower, boolean lowerInclusive, Object upper, boolean upperInclusive) {
            if (columns.size() != 1) return null;
            List<Integer> result = new ArrayList<>();
            TupleKey lowKey = new TupleKey(lower);
            TupleKey upKey = new TupleKey(upper);
            SortedMap<TupleKey, BitSet> sub;
            long readLock = globalLock.readLock();
            try {


            if (lowerInclusive && upperInclusive) sub = data.subMap(lowKey, true, upKey, true);
            else if (lowerInclusive) sub = data.subMap(lowKey, true, upKey, false);
            else if (upperInclusive) sub = data.subMap(lowKey, false, upKey, true);
            else sub = data.subMap(lowKey, false, upKey, false);
            for (BitSet bs : sub.values()) {
                for (int i = bs.nextSetBit(0); i >= 0; i = bs.nextSetBit(i + 1)) result.add(i);
            }
            }finally {
                globalLock.unlockRead(readLock);
            }
            return result;
        }

        private boolean isPrefixMatch(TupleKey prefix, TupleKey full) {
            if (prefix.size() > full.size()) return false;
            for (int i = 0; i < prefix.size(); i++) {
                if (!Objects.equals(prefix.get(i), full.get(i))) return false;
            }
            return true;
        }

        private int compare(Object a, Object b) {
            if (a == null && b == null) return 0;
            if (a == null) return -1;
            if (b == null) return 1;
            if (a instanceof Comparable && b instanceof Comparable) return ((Comparable) a).compareTo(b);
            return a.toString().compareTo(b.toString());
        }
    }