package jl.table;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.util.*;
import static jl.table.ColuCore.*;
import static org.junit.jupiter.api.Assertions.*;

class QueryEngineTest {

    private HyperColuTable employees;
    private HyperColuTable departments;

    @BeforeEach
    void setUp() {
        // Employee table
        employees = new HyperColuTable(Arrays.asList("id", "name", "salary", "dept_id", "city"));
        employees.insertRow(Arrays.asList(1, "Alice", 80000, 1, "NY"));
        employees.insertRow(Arrays.asList(2, "Bob", 90000, 1, "NY"));
        employees.insertRow(Arrays.asList(3, "Charlie", 110000, 2, "SF"));
        employees.insertRow(Arrays.asList(4, "David", 75000, 2, "SF"));
        employees.insertRow(Arrays.asList(5, "Eve", 120000, 2, "LA"));
        employees.insertRow(Arrays.asList(6, "Frank", null, 3, "NY")); // Null salary
        employees.insertRow(Arrays.asList(7, "Grace", 95000, null, "SF")); // Null dept_id

        // Department table
        departments = new HyperColuTable(Arrays.asList("id", "dept_name"));
        departments.insertRow(Arrays.asList(1, "Engineering"));
        departments.insertRow(Arrays.asList(2, "Sales"));
        departments.insertRow(Arrays.asList(4, "HR")); // No employees in this dept
    }

    @Test
    @DisplayName("[groupBy] should group by a single column and calculate aggregates")
    void testGroupBySingleColumn() {
        List aggSpecs = new ArrayList();
        aggSpecs.add(new BinTuple("salary", AggFunc.SUM));
        aggSpecs.add(new BinTuple("id", AggFunc.COUNT));
        employees.printTable();
        HyperColuTable result = QueryEngine.groupBy(
            employees,
            Collections.singletonList("dept_id"),
            aggSpecs,
            Arrays.asList("dept_id", "total_salary", "employee_count")
        );
        result.printTable();
        assertEquals(4, result.getRowCount());
        // Note: The order is not guaranteed by HashMap, so we need to find the rows.
        for (Row row : result) {
            Object deptId = row.get("dept_id");
            if (deptId != null && deptId.equals(1)) {
                assertEquals(170000.0, (Double) row.get("total_salary"), 0.01);
                assertEquals(2L, row.get("employee_count"));
            } else if (deptId != null && deptId.equals(2)) {
                assertEquals(305000.0, (Double) row.get("total_salary"), 0.01);
                assertEquals(3L, row.get("employee_count"));
            }
        }
    }

    @Test
    @DisplayName("[groupBy] should correctly handle various aggregation functions")
    void testGroupByWithAllAggregations() {
       List aggSpecs = new ArrayList();
        aggSpecs.add(new BinTuple("salary", AggFunc.MIN));
        aggSpecs.add(new BinTuple("salary", AggFunc.MAX));
        aggSpecs.add(new BinTuple("salary", AggFunc.AVG));
        aggSpecs.add(new BinTuple("name", AggFunc.LISTAGG));
        employees.printTable();
        HyperColuTable result = QueryEngine.groupBy(
            employees,
            Collections.singletonList("city"),
            aggSpecs,
            Arrays.asList("city", "min_salary", "max_salary", "avg_salary", "employee_names")
        );

        result.printTable();
        assertEquals(3, result.getRowCount());
        for (Row row : result) {
            if (row.get("city").equals("NY")) {
                assertEquals(80000,  (Integer)row.get("min_salary"), 0.01);
                assertEquals(90000, (Integer) row.get("max_salary"), 0.01);
                assertTrue(((String) row.get("employee_names")).contains("Alice"));
            }
        }
    }

    @Test
    @DisplayName("[join] should perform an INNER JOIN correctly")
    void testInnerJoin() {
        HyperColuTable result = QueryEngine.join(
            employees, departments,
            Collections.singletonList("dept_id"), Collections.singletonList("id"),
            JoinType.INNER,
            null, null, "_dept"
        );

        assertEquals(5, result.getRowCount());
        assertTrue(result.columnFamily.colIndex.containsKey("dept_name"));
    }

    @Test
    @DisplayName("[join] should perform a LEFT JOIN correctly")
    void testLeftJoin() {
        HyperColuTable result = QueryEngine.join(
            employees, departments,
            Collections.singletonList("dept_id"), Collections.singletonList("id"),
            JoinType.LEFT,
            null, null, "_dept"
        );

        assertEquals(7, result.getRowCount());
        // Find the row for Grace, who has a null dept_id
        for (Row row : result) {
            if (row.get("name").equals("Grace")) {
                assertNull(row.get("dept_name"));
            }
        }
    }
    
    @Test
    @DisplayName("[join] should perform a RIGHT JOIN correctly")
    void testRightJoin() {
        HyperColuTable result = QueryEngine.join(
            employees, departments,
            Collections.singletonList("dept_id"), Collections.singletonList("id"),
            JoinType.RIGHT,
            null, null, "_dept"
        );
        
        // Should include the HR department, which has no employees
        boolean hrFound = false;
        for(Row row : result) {
            if("HR".equals(row.get("dept_name"))) {
                hrFound = true;
                assertNull(row.get("name")); // No employee details
            }
        }
        assertTrue(hrFound);
        assertEquals(6, result.getRowCount()); // 5 matched employees + 1 unmatched dept
    }

    @Test
    @DisplayName("[join] should handle conflicting column names by renaming")
    void testJoinWithConflictingColumnNames() {
        // departments table also has an "id" column
        HyperColuTable result = QueryEngine.join(
            employees, departments,
            Collections.singletonList("dept_id"), Collections.singletonList("id"),
            JoinType.INNER,
            null, null, "_dept"
        );

        assertTrue(result.columnFamily.colIndex.containsKey("id"));
        assertTrue(result.columnFamily.colIndex.containsKey("id_dept"));
    }


    @Test
    void testWindowAgg(){
        // 窗口函数示例
        // 一次调用同时计算 5 个窗口函数
        List<WindowSpec> specs = Arrays.asList(
                new WindowSpec(
                        Arrays.asList("dept_id"), Arrays.asList("salary"),
                        WinFunc.RANK, false, null, "rank", null),

                new WindowSpec(
                        Arrays.asList("dept_id"), null,
                        AggFunc.SUM, true, "salary", "dept_sum", null),

                new WindowSpec(
                        Arrays.asList("dept_id"), null,
                        AggFunc.AVG, true, "salary", "dept_avg", null),

                new WindowSpec(
                        Arrays.asList("dept_id"), Arrays.asList("salary"),
                        WinFunc.LAG, false, "salary", "prev_sal", Collections.singletonMap("offset", 1)),

                new WindowSpec(
                        Arrays.asList("dept_id"), Arrays.asList("salary"),
                        WinFunc.FIRST_VALUE, false, "salary", "first_sal", null)
        );
        employees.printTable();
        HyperColuTable table = employees.applyWindows(specs);
        table.printTable();
    }
}