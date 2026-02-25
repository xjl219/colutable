package jl.table;

import java.util.*;

public final class WindowSpec {
        public final List<String> partitionCols;
        public final List<String> orderCols;
        public final int func;               // WinFunc.* 或 AggFunc.*
        public final boolean isAggregate;    // true = 聚合窗口函数
        public final String targetCol;
        public final String outColName;
        public final Map<String, Object> options;

        public WindowSpec(List<String> partitionCols, List<String> orderCols,
                          int func, boolean isAggregate,
                          String targetCol, String outColName,
                          Map<String, Object> options) {
            this.partitionCols = partitionCols != null ? new ArrayList<>(partitionCols) : Collections.emptyList();
            this.orderCols = orderCols != null ? new ArrayList<>(orderCols) : Collections.emptyList();
            this.func = func;
            this.isAggregate = isAggregate;
            this.targetCol = targetCol;
            this.outColName = outColName;
            this.options = options != null ? new HashMap<>(options) : Collections.emptyMap();
        }
    }