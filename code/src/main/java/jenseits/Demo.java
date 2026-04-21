package jenseits;

import jenseits.setup.Utils;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

import static jenseits.Queries.query1_api;
import static jenseits.Queries.query2_api;
import static jenseits.setup.Utils.*;

public class Demo {
    public static void phase1(Jenseits01 db) throws SQLException {
        db.createHtoy();
        db.createVtoy();

        db.fillHtoy();
        db.fillVtoy();
        printTableOrView(db.conn, "H_toy");
        printTableOrView(db.conn, "V_toy_str");
        printTableOrView(db.conn, "V_toy_int");

        db.createViewH2Vtoy();
        printTableOrView(db.conn, "h2v_toy_str");
        printTableOrView(db.conn, "h2v_toy_int");

        db.createViewVtoyall();
        printTableOrView(db.conn, "v_toy_all");

        db.createViewV2Htoy();
        printTableOrView(db.conn, "v2h_toy");

        db.generate(10,0.8,5, "H");
        printTableOrView(db.conn, "H");
    }

    public static void phase2(Jenseits01 db) throws SQLException {
        db.H2V("h", "v");
        db.V2H("v", "h_view");
        db.V2H_opt("v", "h_view_opt");

        printTableOrView(db.conn,"h_view");
        printTableOrView(db.conn,"h_view_opt");
    }

    public static void phase3(Jenseits01 db, boolean createBenchmarks, boolean showQueryPlan) throws SQLException, IOException {
        // PHASE 3
        db.generate(100_000, 0.9, 10, "h_qplan");
        db.H2V("h_qplan", "v_qplan");
        db.V2H("v_qplan", "h_qplan_view");

        db.createVerticalIndexes("v_qplan");
        db.V2H_opt("v_qplan", "h_qplan_view_opt");

        db.createApiFunctions("v_qplan");

        query1_api(db.conn,1, 5, true);
        query2_api(db.conn, 1, "s1", 5, true);

        // Compare query plans from phase 2 view queries and phase 3 API queries
        if (showQueryPlan) {
            // Query 1 plans:
            System.out.println("### Query 1 plan for horizontal view: ###");
            explainAnalyze(db.conn, "SELECT * FROM h_qplan_view WHERE oid = 1");

            System.out.println("### Query 1 plan for horizontal view optimized: ###");
            explainAnalyze(db.conn, "SELECT * FROM h_qplan_view_opt WHERE oid = 1");

            System.out.println("### Query 1 plan for API function: ###");
            explainAnalyze(db.conn,"SELECT * FROM q_i(1)");

            // Query 2 plans:
            System.out.println("### Query 2 plan for horizontal view: ###");
            explainAnalyze(db.conn,"SELECT oid FROM h_qplan_view WHERE a0001 = 's1'");

            System.out.println("### Query 2 plan for horizontal view optimized: ###");
            explainAnalyze(db.conn,"SELECT oid FROM h_qplan_view_opt WHERE a0001 = 's1'");

            System.out.println("### Query 2 plan for API function: ###");
            explainAnalyze(db.conn,"SELECT * FROM q_ii_str('a0001', 's1')");
        }

        // Combined Benchmarks:
        if (createBenchmarks) {
            int[] H = new int[]{1_000, 10_000, 100_000, 1_000_000};
            int[] A = new int[]{5, 10, 15, 20};
            int[] i = new int[]{1, 2, 3, 4};

            List<Benchmark> benchmarks = db.runCombinedBenchmarks(H, A, i, "benchmark_index_usage.csv");
            printAndExportCSV("benchmark.csv", benchmarks);
        }
    }
}
