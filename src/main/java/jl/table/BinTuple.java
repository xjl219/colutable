package jl.table;

public class BinTuple {
    final String col;
    final Integer agg;

    public BinTuple(String col, Integer agg) {

        this.col = col;
        this.agg = agg;
    }
    public String getkey() {
        return col;
    }
    public Integer getvalue() {
        return agg;
    }
}
