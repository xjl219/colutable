package jl.table;

import java.util.*;

public class SnapshotIterator implements Iterator<Row> {
        private final TableSnapshot snap;
        private final List<Integer> validRows;
        private int idx = 0;

        SnapshotIterator(TableSnapshot s) {
            this.snap = s;
            this.validRows = new ArrayList<>();
            for (int i = 0; i < s.getRowCount(); i++) {
                if (s.isValid(i)) validRows.add(i);
            }
        }

        @Override public boolean hasNext() { return idx < validRows.size(); }
        @Override public Row next() {
            if (!hasNext()) throw new NoSuchElementException();
            return new Row(snap, validRows.get(idx++));
        }
    }