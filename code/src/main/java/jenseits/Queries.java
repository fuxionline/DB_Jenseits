package jenseits;

import java.sql.*;

public class Queries {
    public static void query1(Connection conn, int oid, int columns, String tableName, boolean printToConsole) throws SQLException {
        Statement stmt = conn.createStatement();
        String sql = String.format("SELECT * FROM %s WHERE oid = %d",tableName, oid);

        ResultSet res = stmt.executeQuery(sql);
        if(printToConsole){
            System.out.printf("Query result for oid=%d: ", oid);
            while (res.next()) {
                for (int i = 0; i < columns; i++) {
                    String value = res.getString(i + 2);
                    System.out.printf("%s  ", value == null ? "NULL" : value);
                }
            }
            System.out.println();
        }
    }

    public static void query2(Connection conn, int i, String ai, String tableName, boolean printToConsole) throws SQLException {
        Statement stmt = conn.createStatement();
        String sql = String.format("SELECT oid FROM %s WHERE a%04d = '%s'", tableName, i, ai);

        ResultSet res = stmt.executeQuery(sql);
        if (printToConsole) {
            System.out.printf("Query result for a%04d='%s': ", i, ai);
            while (res.next()) {
                String value = res.getString(1);
                System.out.printf("%s, ", value == null ? "NULL" : value);
            }
        }
    }

    public static void query1_api(Connection conn, int oid, int columns, boolean printToConsole) throws SQLException {
        PreparedStatement ps = conn.prepareStatement("SELECT * FROM q_i(?)");
        ps.setInt(1, oid);
        ResultSet res = ps.executeQuery();

        if (printToConsole) {
            System.out.printf("API query result for oid=%d: ", oid);
            while (res.next()) {
                for (int i = 0; i < columns; i++) {
                    String value = res.getString(i + 2);
                    System.out.printf("%s  ", value == null ? "NULL" : value);
                }
            }
            System.out.println();
        } else {
            while (res.next()) {
                // consume result for fair execution timing
            }
        }
    }

    public static void query2_api(Connection conn, int i, String ai, int columns, boolean printToConsole) throws SQLException {
        boolean isIntColumn = (i % 2 == 0); // passt zu deiner generate()-Logik
        String attributeName = String.format("a%04d", i);
        PreparedStatement ps = conn.prepareStatement(isIntColumn ? "SELECT * FROM q_ii_int(?, ?)" : "SELECT * FROM q_ii_str(?, ?)");
        ps.setString(1, attributeName);

        if (isIntColumn) {
            ps.setInt(2, Integer.parseInt(ai));
        } else {
            ps.setString(2, ai);
        }

        ResultSet res = ps.executeQuery();
        if (printToConsole) {
            System.out.printf("API query result for %s='%s': ", attributeName, ai);
            while (res.next()) {
                System.out.printf("oid=%d ", res.getInt(1));
                for (int col = 0; col < columns; col++) {
                    String value = res.getString(col + 2);
                    System.out.printf("%s  ", value == null ? "NULL" : value);
                }
            }
            System.out.println();
        } else {
            while (res.next()) {
                // consume result for fair execution timing
            }
        }
    }

    public void query1_opt(Connection conn, int oid, int columns, String tableName, boolean printToConsole) throws SQLException {
        String sql = String.format("SELECT * FROM %s WHERE oid = ?", tableName);
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, oid);
            try (ResultSet res = ps.executeQuery()) {
                if (printToConsole) {
                    System.out.printf("Query result for oid=%d: ", oid);
                    while (res.next()) {
                        for (int i = 0; i < columns; i++) {
                            String value = res.getString(i + 2);
                            System.out.printf("%s  ", value == null ? "NULL" : value);
                        }
                    }
                    System.out.println();
                }
            }
        }
    }

    public void query2_opt(Connection conn, int i, String ai, String tableName, boolean printToConsole) throws SQLException {
        boolean isIntColumn = (i % 2 == 0); // passt zu deiner generate()-Logik
        String sql = String.format("SELECT oid FROM %s WHERE a%04d = ?", tableName, i);

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ai);

            try (ResultSet res = ps.executeQuery()) {
                if (printToConsole) {
                    System.out.printf("Query result for a%04d='%s': ", i, ai);
                    while (res.next()) {
                        System.out.printf("%d, ", res.getInt(1));
                    }
                    System.out.println();
                }
            }
        }
    }



}
