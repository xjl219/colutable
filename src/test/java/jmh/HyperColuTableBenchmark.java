package jmh;

import jl.table.HyperColuTable;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * JMH 基准：HyperColuTable 常见操作
 *
 * 说明：
 * - 兼容 Java 8 与 JMH 1.35+（pom 中指定）
 * - 提供 Throughput 与 AverageTime 两种模式的示例
 */
@BenchmarkMode({Mode.Throughput, Mode.AverageTime})
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 10, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 10, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(value = 3)
@State(Scope.Benchmark)
public class HyperColuTableBenchmark {

    // 基本配置（可通过 -p 参数覆盖）
    @Param({"10000"}) public int initialRows;      // 预加载行数
    @Param({"4","16"}) public int threadCount;     // 并发线程数（用于 @Threads）
    @Param({"false","true"}) public boolean enableBloom;

    // 共享表（所有基准方法使用）
    HyperColuTable table;

    // 用于生成随机数据（线程安全）
    ThreadLocal<Random> rnd = ThreadLocal.withInitial(() -> new Random(System.nanoTime()));

    // 用于 getCell 基准：随机行索引池
    int[] rowIndexPool;

    // small helper for join: small right table
    List<String> rightNames = Arrays.asList("gid", "meta");
    List<Byte> rightTypes = Arrays.asList(jl.table.ColuCore.ColType.STRING, jl.table.ColuCore.ColType.STRING);
    HyperColuTable smallRight;

    @Setup(Level.Trial)
    public void setup() {
        // create table schema
        List<String> names = Arrays.asList("id", "grp", "val", "name");
        List<Byte> types = Arrays.asList(jl.table.ColuCore.ColType.INT, jl.table.ColuCore.ColType.STRING,
                jl.table.ColuCore.ColType.DOUBLE, jl.table.ColuCore.ColType.STRING);
        table = new HyperColuTable(names, types, enableBloom);

        // preload rows
        for (int i = 0; i < initialRows; i++) {
            table.insertRow(Arrays.asList(i, "G" + (i % 100), (double) (i % 1000), "name" + (i % 50)));
        }

        int rc = table.getRowCount();
        rowIndexPool = new int[Math.max(1, Math.min(rc, 10000))];
        Random r = new Random(12345);
        for (int i = 0; i < rowIndexPool.length; i++) rowIndexPool[i] = r.nextInt(rc);

        // prepare small right table for join
        smallRight = new HyperColuTable(rightNames, rightTypes, false);
        for (int i = 0; i < 200; i++) smallRight.insertRow(Arrays.asList("G" + i, "meta" + i));
    }

    @TearDown(Level.Trial)
    public void tearDown() {
        if (table != null) table.close();
        if (smallRight != null) smallRight.close();
    }

    // -------------------------
    // 基准方法：写（insertRow）
    // -------------------------
    @Benchmark
    @Threads(value = 1)
    public void write_singleThread() {
        int id = rnd.get().nextInt(Integer.MAX_VALUE);
        table.insertRow(Arrays.asList(id, "G" + (id % 100), rnd.get().nextDouble() * 1000.0, "n" + (id % 100)));
    }

    @Benchmark
    @Threads(value = 0) // JMH will substitute threadCount via CLI -t; keep 0 here for clarity in code listing
    public void write_concurrent() {
        int id = rnd.get().nextInt(Integer.MAX_VALUE);
        table.insertRow(Arrays.asList(id, "G" + (id % 100), rnd.get().nextDouble() * 1000.0, "n" + (id % 100)));
    }

    // -------------------------
    // 基准方法：读（getCell）
    // -------------------------
    @Benchmark
    @Threads(value = 1)
    public Object read_singleThread() {
        int idx = rowIndexPool[Math.abs(rnd.get().nextInt()) % rowIndexPool.length];
        return table.getCell(idx, 2); // read "val" column
    }

    @Benchmark
    @Threads(value = 0)
    public Object read_concurrent() {
        int idx = rowIndexPool[Math.abs(rnd.get().nextInt()) % rowIndexPool.length];
        return table.getCell(idx, 2);
    }

//    // -------------------------
//    // 基准方法：groupBy（聚合）
//    // -------------------------
//    @Benchmark
//    @Threads(value = 1)
//    public HyperColuTable group_singleThread() {
//        return table.groupBy(Arrays.asList("grp"), Collections.singletonMap("val", HyperColuTable.AggFunc.SUM),
//                Arrays.asList("grp", "sum_val"));
//    }
//
//    @Benchmark
//    @Threads(value = 0)
//    public HyperColuTable group_concurrent() {
//        return table.groupBy(Arrays.asList("grp"), Collections.singletonMap("val", HyperColuTable.AggFunc.SUM),
//                Arrays.asList("grp", "sum_val"));
//    }
//
//    // -------------------------
//    // 基准方法：join（哈希连接）
//    // -------------------------
//    @Benchmark
//    @Threads(value = 1)
//    public HyperColuTable join_singleThread() {
//        return table.join(smallRight, Arrays.asList("grp"), Arrays.asList("gid"), HyperColuTable.JoinType.INNER,
//                Arrays.asList("grp", "val"), Arrays.asList("meta"), "_r");
//    }
//
//    @Benchmark
//    @Threads(value = 0)
//    public HyperColuTable join_concurrent() {
//        return table.join(smallRight, Arrays.asList("grp"), Arrays.asList("gid"), HyperColuTable.JoinType.INNER,
//                Arrays.asList("grp", "val"), Arrays.asList("meta"), "_r");
//    }
//
//    // -------------------------
//    // 基准方法：compact（压缩/重写）
//    // -------------------------
//    @Benchmark
//    @Threads(value = 1)
//    public void compact_singleThread() {
//        table.compact();
//    }
//
//    @Benchmark
//    @Threads(value = 0)
//    public void compact_concurrent() {
//        table.compact();
//    }

    // -------------------------
    // 说明：
    // - 在运行时通过 JMH CLI 指定线程数，例如：
    //   - 单线程写：-t 1 -bm throughput -wi 5 -i 5
    //   - 并发写： -t 16  （或使用 -p threadCount=16）
    // - 这里把 methods 分为 singleThread 与 concurrent 两组，实际运行时用 -t 指定线程数覆盖。
    // -------------------------
    public static void main(String [] args) throws Exception{
        Options opt = new OptionsBuilder()
                .include(HyperColuTableBenchmark.class.getSimpleName())
                .forks(1)
                .threads(1)
                .warmupIterations(10) //预热次数
                .measurementIterations(10) //真正执行次数
                .build();

        new Runner(opt).run();
    }
}
