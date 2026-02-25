package jl.table;

/**
 * ColuCore 核心接口，定义了列式内存引擎中使用的核心常量。
 * <p>
 * 这个接口作为所有核心数据类型、聚合函数、窗口函数和连接类型的中央注册表，
 * 为整个系统提供了一致的、静态的标识符。
 * <p>
 * 通过将这些常量集中在此处，可以简化代码、减少魔法数字，并提高可维护性。
 */
public interface ColuCore {

    /**
     * 定义支持的列数据类型。
     * 每种类型都有一个唯一的字节标识符。
     */
    public static final class ColType {
        /** 整数类型 (32-bit signed integer) */
        public static final byte INT     = 0;
        /** 长整数类型 (64-bit signed integer) */
        public static final byte LONG    = 1;
        /** 双精度浮点数类型 (64-bit floating-point) */
        public static final byte DOUBLE  = 2;
        /** 字符串类型，通常使用字典编码进行优化 */
        public static final byte STRING  = 3;
        /** 高精度十进制数类型 */
        public static final byte DECIMAL = 4;
        /** 通用对象类型，用于存储无法归入其他基本类型的复杂对象 */
        public static final byte OBJECT  = 5;
        /** 使用行程长度编码（Run-Length Encoding）的整数类型，用于压缩连续重复的整数值 */
        public static final byte RLE_INT  = 6;
        /** 使用行程长度编码（Run-Length Encoding）的长整数类型，用于压缩连续重复的长整数值 */
        public static final byte RLE_LONG = 7;

        private ColType() {}
    }

    /**
     * 定义支持的聚合函数。
     * 这些函数用于对一组值进行计算，通常与 GROUP BY 子句一起使用。
     */
    public static final class AggFunc {
        /** 求和 */
        public static final int SUM                   = 0;
        /** 计数 */
        public static final int COUNT                 = 1;
        /** 平均值 */
        public static final int AVG                   = 2;
        /** 最小值 */
        public static final int MIN                   = 3;
        /** 最大值 */
        public static final int MAX                   = 4;
        /** 标准差 */
        public static final int STDDEV                = 5;
        /** 方差 */
        public static final int VARIANCE              = 6;
        /** 近似去重计数，例如使用 HyperLogLog 算法 */
        public static final int APPROX_COUNT_DISTINCT = 7;
        /** 字符串连接聚合 */
        public static final int LISTAGG               = 8;
        /** 将值聚合到一个数组中 */
        public static final int ARRAY_AGG             = 9;

        private AggFunc() {}
    }

    /**
     * 定义支持的窗口函数。
     * 窗口函数对与当前行相关的行集（窗口）执行计算。
     */
    public static final class WinFunc {
        /** 为窗口中的每一行分配一个从 1 开始的唯一序号 */
        public static final int ROW_NUMBER   = 0;
        /** 计算窗口中行的排名，相同的值会得到相同的排名，但后续排名会跳跃 */
        public static final int RANK         = 1;
        /** 计算窗口中行的排名，相同的值会得到相同的排名，且后续排名不会跳跃 */
        public static final int DENSE_RANK   = 2;
        /** 将有序分区划分为指定数量的桶，并为每一行分配一个桶号 */
        public static final int NTILE        = 3;
        /** 计算行的百分比排名 */
        public static final int PERCENT_RANK = 4;
        /** 计算累积分布 */
        public static final int CUME_DIST    = 5;
        /** 获取相对于当前行指定偏移量的先前行的值 */
        public static final int LAG          = 6;
        /** 获取相对于当前行指定偏移量的后续行的值 */
        public static final int LEAD         = 7;
        /** 获取窗口分区中的第一个值 */
        public static final int FIRST_VALUE  = 8;
        /** 获取窗口分区中的最后一个值 */
        public static final int LAST_VALUE   = 9;
        /** 获取窗口分区中第 N 个值 */
        public static final int NTH_VALUE    = 10;

        private WinFunc() {}
    }

    /**
     * 定义支持的表连接类型。
     */
    public static final class JoinType {
        /** 内连接：只返回两个表中连接键匹配的行 */
        public static final int INNER   = 0;
        /** 左连接：返回左表的所有行，以及右表中匹配的行 */
        public static final int LEFT    = 1;
        /** 右连接：返回右表的所有行，以及左表中匹配的行 */
        public static final int RIGHT   = 2;
        /** 全外连接：返回左表和右表中的所有行 */
        public static final int FULL    = 3;
        /** 交叉连接：返回两个表的笛卡尔积 */
        public static final int CROSS   = 4;
        /** 自连接：表与自身进行连接 */
        public static final int SELF    = 5;
        /** 自然连接：在两个表中所有同名列上进行等值连接 */
        public static final int NATURAL = 6;
        /** 半连接：根据右表中的匹配项，返回左表中的行，不重复 */
        public static final int SEMI    = 7;
        /** 反半连接：返回在右表中没有匹配项的左表行 */
        public static final int ANTI    = 8;
        /** Theta 连接：使用除了等号之外的比较运算符进行连接 */
        public static final int THETA   = 9;

        private JoinType() {}
    }
}
