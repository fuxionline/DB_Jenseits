package jenseits.setup;

import jenseits.Benchmark;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.*;
import java.util.List;

public class Utils {
    public static void exportBenchmarksToCsv(List<Benchmark> benchmarks, Path outputPath, Benchmark.ExportVariant variant) throws IOException {
        Path parent = outputPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        try (BufferedWriter writer = Files.newBufferedWriter(
                outputPath,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
        )) {
            writer.write(Benchmark.csvHeader(variant));
            writer.newLine();

            for (Benchmark benchmark : benchmarks) {
                writer.write(benchmark.toCsvRow(variant));
                writer.newLine();
            }
        }
    }

    public static String getTableHead(Benchmark.ExportVariant variant) {
        boolean indexed = variant == Benchmark.ExportVariant.INDEXED;
        StringBuilder tableHead = new StringBuilder();

        tableHead.append("|").append("-".repeat(17)).append("|").append("-".repeat(11)).append("|").append("-".repeat(6)).append("|").append("-".repeat(8)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(11)).append("|").append("-".repeat(17)).append("|");
        tableHead.append("\n");
        tableHead.append(String.format("| %15s | %9s | %4s | %6s | %8s | %8s | %8s | %8s | %8s | %8s | %9s | %15s |",
                "Benchmark", "H", "A", "S", "Q1 H", "Q1 Vopt", "Q1 API", "Q2 H", "Q2 Vopt", "Q2 API", "Storage H", indexed ? "Storage V idx" : "Storage V"));
        tableHead.append("\n");
        tableHead.append("|").append("-".repeat(17)).append("|").append("-".repeat(11)).append("|").append("-".repeat(6)).append("|").append("-".repeat(8)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(11)).append("|").append("-".repeat(17)).append("|");
        return tableHead.toString();
    }

    public static void printAndExportCSV(String path, List<Benchmark> benchmarks, Benchmark.ExportVariant variant) throws IOException {
        System.out.println(getTableHead(variant));
        for (Benchmark b : benchmarks) {
            System.out.println(b.toTableRow(variant));
        }

        Path benchmarkCsvPath = Path.of(path);
        exportBenchmarksToCsv(benchmarks, benchmarkCsvPath, variant);
        System.out.printf("Exported benchmark CSV to %s%n", benchmarkCsvPath.toAbsolutePath());
    }

    public static void resetPostgresIndexUsageStats(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("SELECT pg_stat_reset()");
        }
        conn.commit();
    }

    public static void initPostgresIndexUsageStatsCsv(String path) throws IOException {
        Path outputPath = Path.of(path);
        Path parent = outputPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        try (BufferedWriter writer = Files.newBufferedWriter(
                outputPath,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
        )) {
            writer.write("benchmark,variant,schema,table,index,idx_scan,idx_tup_read,idx_tup_fetch");
            writer.newLine();
        }
    }

    public static void appendPostgresIndexUsageStats(
            Connection conn,
            String path,
            String benchmark,
            String variant
    ) throws SQLException, IOException {
        conn.commit();

        String sql = """
                SELECT
                    schemaname,
                    relname,
                    indexrelname,
                    idx_scan,
                    idx_tup_read,
                    idx_tup_fetch
                FROM pg_stat_user_indexes
                ORDER BY relname, indexrelname
                """;

        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql);
             BufferedWriter writer = Files.newBufferedWriter(
                     Path.of(path),
                     StandardCharsets.UTF_8,
                     StandardOpenOption.CREATE,
                     StandardOpenOption.APPEND,
                     StandardOpenOption.WRITE
             )) {
            while (rs.next()) {
                writer.write(String.join(",",
                        benchmark,
                        variant,
                        rs.getString("schemaname"),
                        rs.getString("relname"),
                        rs.getString("indexrelname"),
                        Long.toString(rs.getLong("idx_scan")),
                        Long.toString(rs.getLong("idx_tup_read")),
                        Long.toString(rs.getLong("idx_tup_fetch"))
                ));
                writer.newLine();
            }
        }
    }

    public static void exportPostgresIndexUsageStats(Connection conn, String path) throws SQLException, IOException {
        conn.commit();

        Path outputPath = Path.of(path);
        Path parent = outputPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        String sql = """
                SELECT
                    schemaname,
                    relname,
                    indexrelname,
                    idx_scan,
                    idx_tup_read,
                    idx_tup_fetch
                FROM pg_stat_user_indexes
                ORDER BY relname, indexrelname
                """;

        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql);
             BufferedWriter writer = Files.newBufferedWriter(
                     outputPath,
                     StandardCharsets.UTF_8,
                     StandardOpenOption.CREATE,
                     StandardOpenOption.TRUNCATE_EXISTING,
                     StandardOpenOption.WRITE
             )) {
            writer.write("schema,table,index,idx_scan,idx_tup_read,idx_tup_fetch");
            writer.newLine();

            while (rs.next()) {
                writer.write(String.join(",",
                        rs.getString("schemaname"),
                        rs.getString("relname"),
                        rs.getString("indexrelname"),
                        Long.toString(rs.getLong("idx_scan")),
                        Long.toString(rs.getLong("idx_tup_read")),
                        Long.toString(rs.getLong("idx_tup_fetch"))
                ));
                writer.newLine();
            }
        }

        System.out.printf("Exported index usage CSV to %s%n", outputPath.toAbsolutePath());
    }

    public static void printTableOrView(Connection conn, String tableName) throws SQLException {
        System.out.println();
        System.out.println("### " + tableName + " ###");

        String sql = "SELECT * FROM " + tableName;
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            ResultSetMetaData meta = rs.getMetaData();
            int columnCount = meta.getColumnCount();

            String[] headers = new String[columnCount];
            for (int i = 0; i < columnCount; i++) {
                headers[i] = meta.getColumnLabel(i + 1);
            }

            // header
            for (int i = 0; i < columnCount; i++) {
                System.out.printf("%-8s ", headers[i]);
            }
            System.out.println();
            for (int i = 0; i < columnCount; i++) {
                System.out.print("-".repeat(8) + " ");
            }
            System.out.println();

            // rows
            while (rs.next()) {
                for (int i = 0; i < columnCount; i++) {
                    String value = rs.getString(i + 1);
                    System.out.printf("%-8s ", value == null ? "NULL" : value);
                }
                System.out.println();
            }
        }
    }

    public static long relationSizeBytes(Connection conn, String qualifiedRelationName) throws SQLException {
        String sql = "SELECT COALESCE(pg_total_relation_size(to_regclass(?)), 0)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, qualifiedRelationName); // e.g. public.h, public.v_str
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public static long relationDataSizeBytes(Connection conn, String qualifiedRelationName) throws SQLException {
        String sql = "SELECT COALESCE(pg_relation_size(to_regclass(?)), 0)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, qualifiedRelationName);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public static void explainAnalyze(Connection conn, String sql) throws SQLException {
        Statement stmt = conn.createStatement();
        ResultSet res = stmt.executeQuery("EXPLAIN ANALYZE " + sql);

        while (res.next()) {
            System.out.println(res.getString(1));
        }
    }
}
