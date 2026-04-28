package jenseits;

import jenseits.setup.*;
import java.io.IOException;
import java.sql.*;
import java.util.*;

import static jenseits.setup.Database.POSTGRESQL;
import static jenseits.setup.Utils.*;

public class Jenseits01 {
    public Connection conn;

    public Jenseits01(Database database) throws SQLException, ClassNotFoundException {
        conn = DB.getConnection(database);
    }

    public void createHtoy() throws SQLException {
        Statement stmt = conn.createStatement();
        stmt.execute("DROP TABLE IF EXISTS H_toy CASCADE");
        stmt.execute("CREATE TABLE H_toy (oid INTEGER , a1 VARCHAR(255), a2 VARCHAR(255), a3 INTEGER)");
        conn.commit();
    }

    public void createVtoy() throws SQLException {
        Statement stmt = conn.createStatement();
        stmt.execute("DROP TABLE IF EXISTS V_toy_str CASCADE");
        stmt.execute("DROP TABLE IF EXISTS V_toy_int CASCADE");
        stmt.execute("CREATE TABLE V_toy_str (oid INTEGER , key VARCHAR(255), value VARCHAR(255))");
        stmt.execute("CREATE TABLE V_toy_int (oid INTEGER , key VARCHAR(255), value INTEGER)");
        conn.commit();
    }

    public void fillHtoy() throws SQLException {
        Statement stmt = conn.createStatement();
        stmt.execute("INSERT INTO H_toy VALUES (1, 'a', 'b', NULL)");
        stmt.execute("INSERT INTO H_toy VALUES (2, NULL, 'c', 2)");
        stmt.execute("INSERT INTO H_toy VALUES (3, NULL, NULL, 3)");
        stmt.execute("INSERT INTO H_toy VALUES (4, NULL, NULL, NULL)");
        conn.commit();
    }

    public void fillVtoy() throws SQLException {
        Statement stmt = conn.createStatement();
        // int columns
        stmt.execute("INSERT INTO V_toy_str VALUES (1, 'a1', 'a')");
        stmt.execute("INSERT INTO V_toy_str VALUES (1, 'a2', 'b')");
        stmt.execute("INSERT INTO V_toy_str VALUES (2, 'a2', 'c')");

        // string columns
        stmt.execute("INSERT INTO V_toy_int VALUES (2, 'a3', 2)");
        stmt.execute("INSERT INTO V_toy_int VALUES (3, 'a3', 3)");
        stmt.execute("INSERT INTO V_toy_int VALUES (4, 'ai', NULL)");
        conn.commit();
    }

    public void createViewH2Vtoy() throws SQLException {
        Statement stmt = conn.createStatement();
        stmt.execute("DROP VIEW IF EXISTS h2v_toy_str");
        stmt.execute("DROP VIEW IF EXISTS h2v_toy_int");
        stmt.execute("""
                CREATE OR REPLACE VIEW h2v_toy_str AS
                SELECT oid, 'a1' AS key, a1 AS value
                FROM H_toy
                WHERE a1 IS NOT NULL
                
                UNION ALL
                
                SELECT oid, 'a2' AS key, a2 AS value
                FROM H_toy
                WHERE a2 IS NOT NULL
                """);
        stmt.execute("""
                CREATE OR REPLACE VIEW h2v_toy_int AS
                SELECT oid, 'a3' AS key, a3 AS value
                FROM H_toy
                WHERE a3 IS NOT NULL
                
                UNION ALL
                
                SELECT oid, 'ai' AS key, NULL as value
                FROM H_toy
                WHERE a1 IS NULL AND a2 IS NULL AND a3 IS NULL
                """);
        conn.commit();
    }

    public void createViewV2Htoy() throws SQLException {
        Statement stmt = conn.createStatement();
        stmt.execute("DROP VIEW IF EXISTS v2h_toy");
        stmt.execute("""
                CREATE OR REPLACE VIEW v2h_toy AS
                WITH oids AS (
                        SELECT oid FROM V_toy_str
                        UNION
                        SELECT oid FROM V_toy_int
                )
                SELECT oids.oid as oid, V1.value AS a1, V2.value AS a2, V3.value as a3
                FROM oids
                LEFT OUTER JOIN V_toy_str as V1 ON oids.oid = V1.oid AND V1.key = 'a1'
                LEFT OUTER JOIN V_toy_str as V2 ON oids.oid = V2.oid AND V2.key = 'a2'
                LEFT OUTER JOIN V_toy_int as V3 ON oids.oid = V3.oid AND V3.key = 'a3'
                ORDER BY oids.oid
                """);
        conn.commit();
    }

    public void createViewVtoyall() throws SQLException {
        Statement stmt = conn.createStatement();
        stmt.execute("DROP VIEW IF EXISTS V_toy_all");
        stmt.execute("""
                CREATE OR REPLACE VIEW V_toy_all AS
                SELECT oid, key, value FROM V_toy_str
                UNION ALL
                SELECT oid, key, CAST(value AS VARCHAR) FROM V_toy_int
                """);
        conn.commit();
    }

    public void generate(int num_tuples, double sparsity, int num_attributes, String tableName) throws SQLException {
        if (num_attributes > 1599) {
            throw new IllegalArgumentException("num_attributes must be <= 1599");
        }
        if (num_tuples <= 0 || num_attributes <= 0) {
            throw new IllegalArgumentException("num_tuples and num_attributes must be > 0");
        }
        if (sparsity < 0 || sparsity > 1) {
            throw new IllegalArgumentException("sparsity must be between 0 and 1");
        }

        int nullsPerColumn = (int) Math.round(num_tuples * sparsity);
        int maxDuplicatesPerValue = 5;

        List<ColumnType> columnTypes = new ArrayList<>(num_attributes);
        for (int i = 1; i <= num_attributes; i++) {
            //columnTypes.add(Math.random() >= 0.5 ? ColumnType.INTEGER : ColumnType.STRING);
            columnTypes.add(i % 2 == 0 ? ColumnType.INTEGER : ColumnType.STRING);
        }

        Statement stmt = conn.createStatement();
        stmt.execute(String.format("DROP TABLE IF EXISTS %s CASCADE", tableName));

        // create table with dynamic columns
        StringBuilder createTable = new StringBuilder(String.format("CREATE TABLE %s (oid INTEGER PRIMARY KEY", tableName));
        for (int i = 1; i <= num_attributes; i++) {
            createTable.append(", a").append(String.format("%04d", i)).append(columnTypes.get(i - 1) == ColumnType.STRING ? " VARCHAR(255)" : " INTEGER");
        }
        createTable.append(")");
        stmt.execute(createTable.toString());

        // generate column values with specified sparsity and duplicates
        List<List<Object>> columnValues = new ArrayList<>(num_attributes);
        for (int idx = 0; idx < num_attributes; idx++) {
            // add null values
            List<Object> values = new ArrayList<>(num_tuples);
            for (int i = 0; i < nullsPerColumn; i++) {
                values.add(null);
            }

            int nonNullLeft = num_tuples - nullsPerColumn;
            int currentValue = 1;
            // add non-null values with some duplicates
            while (nonNullLeft > 0) {
                Object value = columnTypes.get(idx) == ColumnType.STRING ? "s" + currentValue : currentValue;
                for (int repeat = 0; repeat < maxDuplicatesPerValue && nonNullLeft > 0; repeat++) {
                    values.add(value);
                    nonNullLeft--;
                }
                currentValue++;
            }
            Collections.shuffle(values);
            columnValues.add(values);
        }

        for (int row = 0; row < num_tuples; row++) {
            StringBuilder insertTuple = new StringBuilder();
            insertTuple.append(String.format("INSERT INTO %s VALUES (", tableName)).append(row + 1);
            for (int col = 0; col < num_attributes; col++) {
                Object value = columnValues.get(col).get(row);
                insertTuple.append(", ");
                if (value == null) {
                    insertTuple.append("NULL");
                } else if (columnTypes.get(col) == ColumnType.STRING) {
                    insertTuple.append("'").append(value).append("'");
                } else {
                    insertTuple.append(value);
                }
            }
            insertTuple.append(")");
            stmt.execute(insertTuple.toString());
        }

        conn.commit();
    }

    // ### PHASE 2 methods ###

    public void H2V(String source_table, String target_table) throws SQLException {
        Statement stmt = conn.createStatement();
        // drop existing table
        stmt.execute(String.format("DROP TABLE IF EXISTS %s_%s CASCADE", target_table, "str"));
        stmt.execute(String.format("DROP TABLE IF EXISTS %s_%s CASCADE", target_table, "int"));
        stmt.execute(String.format("DROP TABLE IF EXISTS %s_%s CASCADE", target_table, "null"));

        List<String> column_names = new ArrayList<>();
        List<String> column_types = new ArrayList<>();

        // get column names and types from information_schema
        String query = String.format("""
                SELECT column_name, data_type
                FROM information_schema.columns
                WHERE table_name = '%s'
                  AND column_name <> 'oid'
                ORDER BY ordinal_position
                """, source_table);

        ResultSet res = stmt.executeQuery(query);

        while (res.next()) {
            column_names.add(res.getString("column_name"));
            column_types.add(res.getString("data_type"));
        }

        // create set of unique column types
        Set<String> unique_types = new HashSet<>(column_types);

        // for each unique column type, create a vertical table
        for(String type : unique_types) {
            StringBuilder sql = new StringBuilder();
            ArrayList<String> unionAll_parts = new ArrayList<>();

            sql.append("CREATE TABLE ")
                    .append(target_table)
                    .append("_")
                    .append(type.startsWith("character") ? "str" : "int")
                    .append(" AS\n\n");

            // search for matching columns and create SELECT statement
            for(int i = 0; i < column_names.size(); i++) {
                String col_name = column_names.get(i);
                String col_type = column_types.get(i);

                if(col_type.equals(type)) {
                    unionAll_parts.add(
                            String.format("""
                                    SELECT oid, '%s' AS key, %s AS value
                                    FROM %s
                                    WHERE %s IS NOT NULL
                                    """, col_name, col_name, source_table, col_name)
                    );
                }
            }

            // combine all parts with UNION ALL into one relation
            sql.append(String.join("\nUNION ALL\n\n", unionAll_parts));

            // System.out.println(sql);

            stmt.execute(sql.toString());
        }

        // create additional table for oids with all NULL values
        StringBuilder null_sql = new StringBuilder();
        null_sql.append("CREATE TABLE ")
                .append(target_table)
                .append("_null AS\n\n")
                .append("SELECT oid, 'ai' AS key, NULL as value\n")
                .append("FROM ").append(source_table).append("\n")
                .append("WHERE ");

        for(int i = 0; i < column_names.size(); i++) {
            null_sql.append(column_names.get(i)).append(" IS NULL");
            if(i < column_names.size() - 1) {
                null_sql.append(" AND ");
            }
        }

        stmt.execute(null_sql.toString());

        conn.commit();
    }


    public void V2H(String source_table, String target_table) throws SQLException {
        Statement stmt = conn.createStatement();
        // drop existing table
        stmt.execute(String.format("DROP VIEW IF EXISTS %s CASCADE", target_table));

        // get column names together with their source type from vertical tables
        String query = String.format("""
            SELECT key, 'str' AS source_type FROM %s_str
            UNION
            SELECT key, 'int' AS source_type FROM %s_int
            ORDER BY key;
            """, source_table, source_table);

        ResultSet res = stmt.executeQuery(query);
        ArrayList<String> column_names = new ArrayList<>();
        List<String> column_source_types = new ArrayList<>();

        while (res.next()) {
            column_names.add(res.getString("key"));
            column_source_types.add(res.getString("source_type"));
        }

        StringBuilder sql = new StringBuilder();

        sql.append("CREATE VIEW ").append(target_table).append(" AS\n");

        // get all unique oids from the vertical tables as relation oids
        sql.append("WITH oids AS (")
                .append("SELECT oid FROM ").append(source_table).append("_str")
                .append(" UNION ")
                .append("SELECT oid FROM ").append(source_table).append("_int")
                .append(" UNION ")
                .append("SELECT oid FROM ").append(source_table).append("_null)\n");

        // combine all vertical tables into one relation v_all
        sql.append(", v_all AS (")
                .append("SELECT oid, key, value::VARCHAR FROM ").append(source_table).append("_str\n")
                .append("UNION ALL ")
                .append("SELECT oid, key, value::VARCHAR FROM ").append(source_table).append("_int\n")
                .append("UNION ALL ")
                .append("SELECT oid, key, value::VARCHAR FROM ").append(source_table).append("_null)\n");

        // create select statement with all columns
        sql.append("SELECT oids.oid as oid");

        for (int i = 0; i < column_names.size(); i++) {
            String col_name = column_names.get(i);
            String source_type = column_source_types.get(i);
            // e.g. V1.value AS a0001
            if (source_type.equals("int")) {
                sql.append(String.format(", V%d.value::INTEGER AS %s", i + 1, col_name));
            } else {
                sql.append(String.format(", V%d.value AS %s", i + 1, col_name));
            }
        }

        sql.append("\nFROM oids\n");

        // left outer join for each column to get the values
        for (int i = 0; i < column_names.size(); i++) {
            String col_name = column_names.get(i);
            // e.g. LEFT OUTER JOIN v_all AS V1 ON oids.oid = V1.oid AND V1.key = 'a0001'
            sql.append(String.format("LEFT OUTER JOIN v_all AS V%d ON oids.oid = V%d.oid AND V%d.key = '%s'\n",
                    i + 1, i + 1, i + 1, col_name));
        }

        sql.append("ORDER BY oids.oid");

        stmt.execute(sql.toString());
        conn.commit();
    }

    public void V2H_opt(String source_table, String target_table) throws SQLException {
        Statement stmt = conn.createStatement();
        // drop existing table
        stmt.execute(String.format("DROP VIEW IF EXISTS %s CASCADE", target_table));

        // get column names together with their source type from vertical tables
        String query = String.format("""
            SELECT key, 'str' AS source_type FROM %s_str
            UNION
            SELECT key, 'int' AS source_type FROM %s_int
            ORDER BY key;
            """, source_table, source_table);

        ResultSet res = stmt.executeQuery(query);
        List<String> column_names = new ArrayList<>();
        List<String> column_source_types = new ArrayList<>();

        while (res.next()) {
            column_names.add(res.getString("key"));
            column_source_types.add(res.getString("source_type"));
        }

//        CREATE VIEW h_view AS
//        WITH v_all AS (
//                SELECT oid, key, value::text AS value FROM v_str
//                UNION ALL
//                SELECT oid, key, value::text AS value FROM v_int
//                UNION ALL
//                SELECT oid, key, value AS value FROM v_null
//        )
//        SELECT oid,
//        MAX(CASE WHEN key = 'a0001' THEN value END) AS a0001,
//        MAX(CASE WHEN key = 'a0002' THEN value END)::integer AS a0002,
//        MAX(CASE WHEN key = 'a0003' THEN value END) AS a0003,
//        MAX(CASE WHEN key = 'a0004' THEN value END)::integer AS a0004,
//        MAX(CASE WHEN key = 'a0005' THEN value END) AS a0005
//        FROM v_all
//        GROUP BY oid
//        ORDER BY oid;


        StringBuilder sql = new StringBuilder();

        sql.append("CREATE VIEW ").append(target_table).append(" AS\n");

        // combine all vertical tables into one relation v_all
        sql.append("WITH v_all AS (")
                .append("SELECT oid, key, value::text AS value FROM ").append(source_table).append("_str\n")
                .append("UNION ALL ")
                .append("SELECT oid, key, value::text AS value FROM ").append(source_table).append("_int\n")
                .append("UNION ALL ")
                .append("SELECT oid, key, value FROM ").append(source_table).append("_null)\n");

        // pivot values back into horizontal columns via aggregation
        sql.append("SELECT oid");

        for (int i = 0; i < column_names.size(); i++) {
            String col_name = column_names.get(i);
            String source_type = column_source_types.get(i);

            if (source_type.equals("int")) {
                sql.append(String.format(", MAX(CASE WHEN key = '%s' THEN value END)::INTEGER AS %s", col_name, col_name));
            } else {
                sql.append(String.format(", MAX(CASE WHEN key = '%s' THEN value END) AS %s", col_name, col_name));
            }
        }

        sql.append("\nFROM v_all\n");
        sql.append("GROUP BY oid\n");
        sql.append("ORDER BY oid");

        stmt.execute(sql.toString());
        conn.commit();
    }

    public void createVerticalIndexes(String vTable) throws SQLException {
        Statement stmt = conn.createStatement();

        // Lookup per oid + key (query1 vertical)
        stmt.execute(String.format(
                "CREATE INDEX IF NOT EXISTS idx_%s_str_oid_key ON %s_str (oid, key)",
                vTable, vTable));
        stmt.execute(String.format(
                "CREATE INDEX IF NOT EXISTS idx_%s_int_oid_key ON %s_int (oid, key)",
                vTable, vTable));
        stmt.execute(String.format(
                "CREATE INDEX IF NOT EXISTS idx_%s_null_oid_key ON %s_null (oid, key)",
        vTable, vTable));

        // Filter key + value -> oid (query2 vertical)
        stmt.execute(String.format(
                "CREATE INDEX IF NOT EXISTS idx_%s_str_key_value_oid ON %s_str (key, value, oid)",
                vTable, vTable));
        stmt.execute(String.format(
                "CREATE INDEX IF NOT EXISTS idx_%s_int_key_value_oid ON %s_int (key, value, oid)",
                vTable, vTable));
        stmt.execute(String.format(
                "CREATE INDEX IF NOT EXISTS idx_%s_null_key_value_oid ON %s_null (key, value, oid)",
                vTable, vTable));

        // ANALYZE to update statistics after creating indexes
        stmt.execute(String.format("ANALYZE %s_str", vTable));
        stmt.execute(String.format("ANALYZE %s_int", vTable));

        conn.commit();
    }

    public void clusterIndex(String tableName) throws SQLException {
        // CLUSTER to physically reorder tables based on the new indexes
        Statement stmt = conn.createStatement();
        stmt.execute(String.format("CLUSTER %s_str USING idx_%s_str_key_value_oid", tableName, tableName));
        stmt.execute(String.format("CLUSTER %s_int USING idx_%s_int_key_value_oid", tableName, tableName));
        conn.commit();
    }

    private long verticalStorageBytes(String vTable) throws SQLException {
        return relationSizeBytes(this.conn, "public." + vTable + "_str")
                + relationSizeBytes(this.conn, "public." + vTable + "_int")
                + relationSizeBytes(this.conn, "public." + vTable + "_null");
    }

    private long verticalStorageBytesNoIndex(String vTable) throws SQLException {
        return relationDataSizeBytes(this.conn, "public." + vTable + "_str")
                + relationDataSizeBytes(this.conn, "public." + vTable + "_int")
                + relationDataSizeBytes(this.conn, "public." + vTable + "_null");
    }

    public List<Benchmark> runCombinedBenchmarks(
            int[] H,
            int[] A,
            int[] i,
            String indexUsageCsvPath
    ) throws SQLException, IOException {
        List<Benchmark> benchmarks = new ArrayList<>();
        int num_benchmarks = H.length * A.length * i.length;
        int current_benchmark = 1;
        boolean exportIndexUsage = indexUsageCsvPath != null && !indexUsageCsvPath.isBlank();

        if (exportIndexUsage) {
            initPostgresIndexUsageStatsCsv(indexUsageCsvPath);
        }

        for (int k : H) {
            for (int l : A) {
                for (int m : i) {
                    Benchmark b = new Benchmark(k, l, m);
                    System.out.println(String.format("Running Combined Benchmark %2d / %2d", current_benchmark, num_benchmarks));
                    this.runCombinedBenchmark(b, 1, indexUsageCsvPath);
                    benchmarks.add(b);
                    current_benchmark++;
                }
            }
        }

        return benchmarks;
    }

    private void runCombinedBenchmark(
            Benchmark b,
            int duration,
            String indexUsageCsvPath
    ) throws SQLException, IOException {
        System.out.printf("Running combined benchmark with H=%d, A=%d, S=%d (s=%.2f)\n", b.H, b.A, b.S, b.s);

        boolean exportIndexUsage = indexUsageCsvPath != null && !indexUsageCsvPath.isBlank();
        Random rand = new Random();
        int maxAi = Math.max(1, (int) Math.round(b.H * b.s / 5));

        String hTable = "h";
        String vTable = "v";
        String hViewOpt = "h_view_opt";

        this.generate(b.H, b.s, b.A, hTable);
        b.storage_h = relationSizeBytes(this.conn, "public." + hTable);
        benchmarkHorizontalQueries(b, duration, hTable, maxAi, rand);

        this.H2V(hTable, vTable);
        b.storage_v = verticalStorageBytesNoIndex(vTable);

        this.V2H_opt(vTable, hViewOpt);
        this.createApiFunctions(vTable);

        benchmarkOptimizedViewQueries(b, duration, hViewOpt, maxAi, rand, false);
        benchmarkApiQueries(b, duration, maxAi, rand, false, exportIndexUsage, indexUsageCsvPath, "v_api_index");

        this.createVerticalIndexes(vTable);
        b.storage_v_index = verticalStorageBytes(vTable);

        benchmarkOptimizedViewQueries(b, duration, hViewOpt, maxAi, rand, true);
        benchmarkApiQueries(b, duration, maxAi, rand, true, exportIndexUsage, indexUsageCsvPath, "v_api_index");
    }

    private void benchmarkHorizontalQueries(
            Benchmark b,
            int duration,
            String hTable,
            int maxAi,
            Random rand
    ) throws SQLException {
        long start = System.nanoTime();
        double qpsQ1 = 0;
        while (System.nanoTime() - start < 1_000_000_000L * duration) {
            int oid = rand.nextInt(b.H) + 1;
            Queries.query1(conn, oid, b.A + 1, hTable, false);
            qpsQ1++;
        }
        b.qps_q1_h = qpsQ1 / duration;

        start = System.nanoTime();
        double qpsQ2 = 0;
        while (System.nanoTime() - start < 1_000_000_000L * duration) {
            int attribute = rand.nextInt(b.A) + 1;
            Queries.query2(conn, attribute, randomAttributeValue(attribute, maxAi, rand), hTable, false);
            qpsQ2++;
        }
        b.qps_q2_h = qpsQ2 / duration;
    }

    private void benchmarkOptimizedViewQueries(
            Benchmark b,
            int duration,
            String hViewOpt,
            int maxAi,
            Random rand,
            boolean indexed
    ) throws SQLException {
        long start = System.nanoTime();
        double qpsQ1 = 0;
        while (System.nanoTime() - start < 1_000_000_000L * duration) {
            int oid = rand.nextInt(b.H) + 1;
            Queries.query1(conn, oid, b.A + 1, hViewOpt, false);
            qpsQ1++;
        }

        start = System.nanoTime();
        double qpsQ2 = 0;
        while (System.nanoTime() - start < 1_000_000_000L * duration) {
            int attribute = rand.nextInt(b.A) + 1;
            Queries.query2(conn, attribute, randomAttributeValue(attribute, maxAi, rand), hViewOpt, false);
            qpsQ2++;
        }

        if (indexed) {
            b.qps_q1_v_optimized_index = qpsQ1 / duration;
            b.qps_q2_v_optimized_index = qpsQ2 / duration;
        } else {
            b.qps_q1_v_optimized_no_index = qpsQ1 / duration;
            b.qps_q2_v_optimized_no_index = qpsQ2 / duration;
        }
    }

    private void benchmarkApiQueries(
            Benchmark b,
            int duration,
            int maxAi,
            Random rand,
            boolean indexed,
            boolean exportIndexUsage,
            String indexUsageCsvPath,
            String variantPrefix
    ) throws SQLException, IOException {
        if (exportIndexUsage && indexed) {
            resetPostgresIndexUsageStats(conn);
        }

        long start = System.nanoTime();
        double qpsQ1 = 0;
        while (System.nanoTime() - start < 1_000_000_000L * duration) {
            int oid = rand.nextInt(b.H) + 1;
            Queries.query1_api(conn, oid, b.A + 1, false);
            qpsQ1++;
        }

        if (exportIndexUsage && indexed) {
            appendPostgresIndexUsageStats(conn, indexUsageCsvPath, b.benchmarkName, variantPrefix + "_Q1");
            resetPostgresIndexUsageStats(conn);
        }

        start = System.nanoTime();
        double qpsQ2 = 0;
        while (System.nanoTime() - start < 1_000_000_000L * duration) {
            int attribute = rand.nextInt(b.A) + 1;
            String value = randomAttributeValue(attribute, maxAi, rand);
            Queries.query2_api(conn, attribute, value, b.A + 1, false);
            qpsQ2++;
        }

        if (exportIndexUsage && indexed) {
            appendPostgresIndexUsageStats(conn, indexUsageCsvPath, b.benchmarkName, variantPrefix + "_Q2");
        }

        if (indexed) {
            b.qps_q1_v_api_index = qpsQ1 / duration;
            b.qps_q2_v_api_index = qpsQ2 / duration;
        } else {
            b.qps_q1_v_api_no_index = qpsQ1 / duration;
            b.qps_q2_v_api_no_index = qpsQ2 / duration;
        }
    }

    private String randomAttributeValue(int attribute, int maxAi, Random rand) {
        int intValue = rand.nextInt(maxAi) + 1;
        return attribute % 2 == 0 ? Integer.toString(intValue) : "s" + intValue;
    }

    // ### PHASE 3 methods ###

    private static class VerticalColumn {
        String name;
        String sourceType;

        VerticalColumn(String name, String sourceType) {
            this.name = name;
            this.sourceType = sourceType;
        }

        String sqlType() {
            return sourceType.equals("int") ? "INTEGER" : "VARCHAR";
        }
    }

    private List<VerticalColumn> getVerticalColumns(String vTable) throws SQLException {
        Statement stmt = conn.createStatement();
        String query = String.format("""
                SELECT key, 'str' AS source_type FROM %s_str
                UNION
                SELECT key, 'int' AS source_type FROM %s_int
                ORDER BY key
                """, vTable, vTable);

        ResultSet res = stmt.executeQuery(query);
        List<VerticalColumn> columns = new ArrayList<>();

        while (res.next()) {
            columns.add(new VerticalColumn(res.getString("key"), res.getString("source_type")));
        }

        return columns;
    }

    private String createApiReturnSignature(List<VerticalColumn> columns) {
        StringBuilder signature = new StringBuilder("oid INTEGER");

        for (VerticalColumn column : columns) {
            signature.append(", ")
                    .append(column.name)
                    .append(" ")
                    .append(column.sqlType());
        }

        return signature.toString();
    }

    private String createApiPivotSelect(List<VerticalColumn> columns) {
        StringBuilder select = new StringBuilder("object_oid AS oid");

        for (VerticalColumn column : columns) {
            select.append(", ");
            if (column.sourceType.equals("int")) {
                select.append(String.format("MAX(CASE WHEN key = '%s' THEN value END)::INTEGER AS %s", column.name, column.name));
            } else {
                select.append(String.format("MAX(CASE WHEN key = '%s' THEN value END)::VARCHAR AS %s", column.name, column.name));
            }
        }

        return select.toString();
    }

    private String createApiVAll(String vTable) {
        return String.format("""
                v_all AS (
                    SELECT vs.oid AS object_oid, vs.key, vs.value::text AS value FROM %s_str AS vs
                    UNION ALL
                    SELECT vi.oid AS object_oid, vi.key, vi.value::text AS value FROM %s_int AS vi
                    UNION ALL
                    SELECT vn.oid AS object_oid, vn.key, vn.value::text AS value FROM %s_null AS vn
                )
                """, vTable, vTable, vTable);
    }

    public void createApiFunctions(String vTable) throws SQLException {
        Statement stmt = conn.createStatement();
        List<VerticalColumn> columns = getVerticalColumns(vTable);
        String returnSignature = createApiReturnSignature(columns);
        String pivotSelect = createApiPivotSelect(columns);
        String vAll = createApiVAll(vTable);

        stmt.execute("DROP FUNCTION IF EXISTS q_i(INTEGER)");
        stmt.execute("DROP FUNCTION IF EXISTS q_ii_str(TEXT, TEXT)");
        stmt.execute("DROP FUNCTION IF EXISTS q_ii_int(TEXT, INTEGER)");

        String qI = String.format("""
                CREATE OR REPLACE FUNCTION q_i(p_oid INTEGER)
                RETURNS TABLE (%s)
                LANGUAGE plpgsql STABLE AS $$
                BEGIN
                    RETURN QUERY
                    WITH %s,
                    selected AS (
                        SELECT *
                        FROM v_all
                        WHERE object_oid = p_oid
                    )
                    SELECT %s
                    FROM selected
                    GROUP BY object_oid
                    ORDER BY object_oid;
                END;
                $$;
                """, returnSignature, vAll, pivotSelect);

        String qIiStr = String.format("""
                CREATE OR REPLACE FUNCTION q_ii_str(p_key TEXT, p_value TEXT)
                RETURNS TABLE (%s)
                LANGUAGE plpgsql STABLE AS $$
                BEGIN
                    RETURN QUERY
                    WITH matching_oids AS (
                        SELECT DISTINCT vs.oid AS object_oid
                        FROM %s_str AS vs
                        WHERE vs.key = p_key AND vs.value = p_value
                    ),
                    %s
                    SELECT %s
                    FROM v_all
                    JOIN matching_oids USING (object_oid)
                    GROUP BY object_oid
                    ORDER BY object_oid;
                END;
                $$;
                """, returnSignature, vTable, vAll, pivotSelect);

        String qIiInt = String.format("""
                CREATE OR REPLACE FUNCTION q_ii_int(p_key TEXT, p_value INTEGER)
                RETURNS TABLE (%s)
                LANGUAGE plpgsql STABLE AS $$
                BEGIN
                    RETURN QUERY
                    WITH matching_oids AS (
                        SELECT DISTINCT vi.oid AS object_oid
                        FROM %s_int AS vi
                        WHERE vi.key = p_key AND vi.value = p_value
                    ),
                    %s
                    SELECT %s
                    FROM v_all
                    JOIN matching_oids USING (object_oid)
                    GROUP BY object_oid
                    ORDER BY object_oid;
                END;
                $$;
                """, returnSignature, vTable, vAll, pivotSelect);

        stmt.execute(qI);
        stmt.execute(qIiStr);
        stmt.execute(qIiInt);
        conn.commit();
    }

    private static String sqlTextLiteral(String value) {
        return "'" + value.replace("'", "''") + "'";
    }

    public void explainAnalyzeQ1API(String vTable, int oid) throws SQLException {
        String sql = String.format("""
                WITH %s,
                selected AS (
                    SELECT *
                    FROM v_all
                    WHERE object_oid = %d
                )
                SELECT %s
                FROM selected
                GROUP BY object_oid
                ORDER BY object_oid
                """, createApiVAll(vTable), oid, createApiPivotSelect(getVerticalColumns(vTable)));
        explainAnalyze(conn, sql);
    }

    public void explainAnalyzeQ2APIStr(String vTable, String key, String value) throws SQLException {
        String sql = String.format("""
                WITH matching_oids AS (
                    SELECT DISTINCT vs.oid AS object_oid
                    FROM %s_str AS vs
                    WHERE vs.key = %s AND vs.value = %s
                ),
                %s
                SELECT %s
                FROM v_all
                JOIN matching_oids USING (object_oid)
                GROUP BY object_oid
                ORDER BY object_oid
                """, vTable, sqlTextLiteral(key), sqlTextLiteral(value),
                createApiVAll(vTable), createApiPivotSelect(getVerticalColumns(vTable)));
        explainAnalyze(conn, sql);
    }

    public void explainAnalyzeQ2APIInt(String vTable, String key, int value) throws SQLException {
        String sql = String.format("""
                WITH matching_oids AS (
                    SELECT DISTINCT vi.oid AS object_oid
                    FROM %s_int AS vi
                    WHERE vi.key = %s AND vi.value = %d
                ),
                %s
                SELECT %s
                FROM v_all
                JOIN matching_oids USING (object_oid)
                GROUP BY object_oid
                ORDER BY object_oid
                """, vTable, sqlTextLiteral(key), value,
                createApiVAll(vTable), createApiPivotSelect(getVerticalColumns(vTable)));
        explainAnalyze(conn, sql);
    }

    public static void main(String[] args) throws Exception {
        Jenseits01 db = new Jenseits01(POSTGRESQL);

        Demo.phase1(db);
        Demo.phase2(db);
        Demo.phase3(db, false,true);

        Demo.presentation1(db);
    }
}
