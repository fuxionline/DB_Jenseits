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

        // Filter key + value -> oid (query2 vertical)
        stmt.execute(String.format(
                "CREATE INDEX IF NOT EXISTS idx_%s_str_key_value_oid ON %s_str (key, value, oid)",
                vTable, vTable));
        stmt.execute(String.format(
                "CREATE INDEX IF NOT EXISTS idx_%s_int_key_value_oid ON %s_int (key, value, oid)",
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

                    this.runBenchmark(b, 1, false, false);
                    double qps_q1_h = b.qps_q1_h;
                    double qps_q2_h = b.qps_q2_h;

                    this.runBenchmark(b, 1, true, true, indexUsageCsvPath, b.benchmarkName, "v_optimized_index");
                    b.qps_q1_h = qps_q1_h;
                    b.qps_q2_h = qps_q2_h;

                    this.runApiBenchmark(b, 1, true, false, indexUsageCsvPath, "api_index");

                    this.runApiBenchmark(b, 1, true, true, indexUsageCsvPath, "api_index_cluster");

                    benchmarks.add(b);
                    current_benchmark++;
                }
            }
        }

        return benchmarks;
    }

    public void runBenchmark(Benchmark b, int duration, boolean useIndex, boolean useOptimisedV2H){
        try {
            runBenchmark(b, duration, useIndex, useOptimisedV2H, null, null, null);
        } catch (SQLException | IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void runBenchmark(
            Benchmark b,
            int duration,
            boolean useIndex,
            boolean useOptimisedV2H,
            String indexUsageCsvPath,
            String benchmarkName,
            String variant
    ) throws SQLException, IOException {
        System.out.printf("Running benchmark with H=%d, A=%d, S=%d (s=%.2f)\n", b.H, b.A, b.S, b.s);
        try {
            boolean exportIndexUsage = indexUsageCsvPath != null && !indexUsageCsvPath.isBlank();
            // Utils
            Random rand = new Random();
            int max_ai = Math.max(1, (int) Math.round(b.H * b.s/5));

            // -------
            // HORIZONTAL
            // generate table for benchmark
            String hTable = "h";
            this.generate(b.H, b.s, b.A, hTable);

            // get storage sizes for table
            // NOTE: unquoted PostgreSQL identifiers are folded to lowercase
            // String hTable = b.table_name.toLowerCase(Locale.ROOT);
            b.storage_h = relationSizeBytes(this.conn, "public." + hTable);


            // ### horizontal benchmarks ###
            // System.out.println("Running queries for horizontal representation...");
            long start = System.nanoTime();
            double qps_q1_h = 0;
            // run queries for 10 seconds
            while(System.nanoTime() - start < 1_000_000_000L * duration) {
                int oid = rand.nextInt(b.H) + 1;
                int num_columns = b.A + 1;

                Queries.query1(conn, oid, num_columns, hTable, false);
                qps_q1_h++;
            }
            b.qps_q1_h = (qps_q1_h / duration);
            // System.out.printf("avg QPS for query 1: %.2f\n", b.qps_q1_h);

            start = System.nanoTime();
            double qps_q2_h = 0;
            while (System.nanoTime() - start < 1_000_000_000L * duration) {
                int i = rand.nextInt(b.A) + 1;
                String ai_value;
                int ai_int_value = rand.nextInt(max_ai)+1;
                // Annahme aus generate(): alle gerade Atribute integer, alle ungerade atribute string
                if (i % 2 == 0) {
                    // INTEGER
                    ai_value = "" + ai_int_value;
                } else {
                    // STRING
                    ai_value = "s" + ai_int_value;
                }
                Queries.query2(conn, i, ai_value, hTable ,false);
                qps_q2_h++;
            }
            b.qps_q2_h = (qps_q2_h / duration);
            // System.out.printf("avg QPS for query 2: %.2f\n", b.qps_q2_h);


            // -------
            // VERTICAL
            // Create vertical representation for this benchmark table
            String vTable = "v";
            this.H2V(hTable, vTable);

            if (useIndex) this.createVerticalIndexes(vTable);

            // get storage sizes for vertical tables
            // Sum all vertical parts; to_regclass() + COALESCE handles missing relations
            b.storage_v =
                    relationSizeBytes(this.conn, "public." + vTable + "_str") + relationSizeBytes(this.conn, "public." + vTable + "_int") +
                            relationSizeBytes(this.conn, "public." + vTable + "_null");

            // System.out.printf("storage_h=%d bytes, storage_v=%d bytes%n", b.storage_h, b.storage_v);

            // ### vertical benchmarks ###
            // System.out.println("Running queries for vertical representation...");


            String h_view = "h_view";

            if (useOptimisedV2H) {
                this.V2H_opt(vTable, h_view);
            } else {
                this.V2H(vTable, h_view);
            }

            if (exportIndexUsage) {
                resetPostgresIndexUsageStats(conn);
            }
            start = System.nanoTime();
            double qps_q1_v = 0;
            while(System.nanoTime() - start < 1_000_000_000L* duration) {
                int oid = rand.nextInt(b.H) + 1;
                int num_columns = b.A + 1;
                Queries.query1(conn, oid, num_columns, h_view, false);
                qps_q1_v++;
            }
            if (exportIndexUsage) {
                appendPostgresIndexUsageStats(conn, indexUsageCsvPath, benchmarkName, variant + "_Q1");
            }

            // this.H2V(vTable + "_h", vTable);
            if (useOptimisedV2H) {
                b.qps_q1_v_optimized = (qps_q1_v / duration);
            } else {
                b.qps_q1_v = (qps_q1_v / duration);
            }
            //System.out.printf("avg QPS for query 1: %.2f\n", b.qps_q1_v);

            // erst Zeit starten oder erst conversion?
            // this.V2H(vTable, h_view);

            if (exportIndexUsage) {
                resetPostgresIndexUsageStats(conn);
            }
            start = System.nanoTime();
            double qps_q2_v = 0;
            while (System.nanoTime() - start < 1_000_000_000L* duration) {
                int i = rand.nextInt(b.A) + 1;
                String ai_value;
                int ai_int_value = rand.nextInt(max_ai)+1;
                // Annahme aus generate(): alle gerade Atribute integer, alle ungerade atribute string
                if (i % 2 == 0) {
                    // INTEGER
                    ai_value = "" + ai_int_value;
                } else {
                    // STRING
                    ai_value = "s" + ai_int_value;
                }
                Queries.query2(conn, i, ai_value , h_view, false);
                qps_q2_v++;
            }
            if (exportIndexUsage) {
                appendPostgresIndexUsageStats(conn, indexUsageCsvPath, benchmarkName, variant + "_Q2");
            }

            if (useOptimisedV2H) {
                b.qps_q2_v_optimized = (qps_q2_v / duration);
            } else {
                b.qps_q2_v = (qps_q2_v / duration);
            }

        } catch (Exception e) {
            throw new RuntimeException(e);
        }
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

    public void runApiBenchmark(Benchmark b, int duration, boolean useIndex, boolean cluster) {
        try {
            runApiBenchmark(b, duration, useIndex, cluster, null, null);
        } catch (SQLException | IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void runApiBenchmark(
            Benchmark b,
            int duration,
            boolean useIndex,
            boolean cluster,
            String indexUsageCsvPath,
            String variant
    ) throws SQLException, IOException {
        System.out.printf("Running API benchmark with H=%d, A=%d, S=%d (s=%.2f)\n", b.H, b.A, b.S, b.s);
        try {
            boolean exportIndexUsage = indexUsageCsvPath != null && !indexUsageCsvPath.isBlank();
            Random rand = new Random();
            int max_ai = Math.max(1, (int) Math.round(b.H * b.s / 5));

            String hTable = "h";
            String vTable = "v";
            this.generate(b.H, b.s, b.A, hTable);
            this.H2V(hTable, vTable);

            if (useIndex) {
                this.createVerticalIndexes(vTable);
            }

            if (cluster) {
                this.clusterIndex(vTable);
            }

            this.createApiFunctions(vTable);

            b.storage_h = relationSizeBytes(this.conn, "public." + hTable);
            b.storage_v =
                    relationSizeBytes(this.conn, "public." + vTable + "_str") +
                    relationSizeBytes(this.conn, "public." + vTable + "_int") +
                    relationSizeBytes(this.conn, "public." + vTable + "_null");

            if (exportIndexUsage) {
                resetPostgresIndexUsageStats(conn);
            }
            long start = System.nanoTime();
            double qps_q1_v_api = 0;
            while(System.nanoTime() - start < 1_000_000_000L * duration) {
                int oid = rand.nextInt(b.H) + 1;
                Queries.query1_api(conn, oid, b.A + 1, false);
                qps_q1_v_api++;
            }
            if (exportIndexUsage) {
                appendPostgresIndexUsageStats(conn, indexUsageCsvPath, b.benchmarkName, variant + "_Q1");
            }

            if (cluster) {
                b.qps_q1_v_api_optimized = (qps_q1_v_api / duration);
            } else {
                b.qps_q1_v_api = (qps_q1_v_api / duration);
            }



            if (exportIndexUsage) {
                resetPostgresIndexUsageStats(conn);
            }
            start = System.nanoTime();
            double qps_q2_v_api = 0;
            while (System.nanoTime() - start < 1_000_000_000L * duration) {
                int attr = rand.nextInt(b.A) + 1;
                int ai_int_value = rand.nextInt(max_ai) + 1;
                String ai_value = attr % 2 == 0 ? "" + ai_int_value : "s" + ai_int_value;
                Queries.query2_api(conn, attr, ai_value, b.A + 1, false);
                qps_q2_v_api++;
            }
            if (exportIndexUsage) {
                appendPostgresIndexUsageStats(conn, indexUsageCsvPath, b.benchmarkName, variant + "_Q2");
            }

            if (cluster) {
                b.qps_q2_v_api_optimized = (qps_q2_v_api / duration);
            } else {
                b.qps_q2_v_api = (qps_q2_v_api / duration);
            }


        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static void main(String[] args) throws Exception {
        Jenseits01 db = new Jenseits01(POSTGRESQL);

        Demo.phase1(db);
        Demo.phase2(db);
        Demo.phase3(db, true,true);
    }
}
