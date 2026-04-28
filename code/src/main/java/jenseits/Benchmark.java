package jenseits;

import java.util.Locale;

public class Benchmark {
    public enum ExportVariant {
        INDEXED,
        NO_INDEX
    }

    public String benchmarkName;
    public int H;
    public int A;
    public int S;
    public double s;

    public double qps_q1_h = 0;
    public double qps_q2_h = 0;

    public double qps_q1_v_optimized_no_index = 0;
    public double qps_q2_v_optimized_no_index = 0;
    public double qps_q1_v_optimized_index = 0;
    public double qps_q2_v_optimized_index = 0;

    public double qps_q1_v_api_no_index = 0;
    public double qps_q2_v_api_no_index = 0;
    public double qps_q1_v_api_index = 0;
    public double qps_q2_v_api_index = 0;

    public long storage_h = 0L;
    public long storage_v = 0L;
    public long storage_v_index = 0L;

    public Benchmark(int H, int A, int i) {
        this.H = H;
        this.A = A;
        this.s = 1 - Math.pow(2, -i);
        this.S = (int) Math.round(H * this.s);
        this.benchmarkName = String.format("B_%d_%d_%d", H, A, i);
    }

    public static String csvHeader(ExportVariant variant) {
        return String.join(",",
                "benchmark",
                "H",
                "A",
                "sparsity_percent",
                "qps_q1_h",
                "qps_q1_v_optimized",
                "qps_q1_v_api",
                "qps_q2_h",
                "qps_q2_v_optimized",
                "qps_q2_v_api",
                "storage_h_bytes",
                variant == ExportVariant.INDEXED ? "storage_v_index_bytes" : "storage_v_bytes"
        );
    }

    public String toCsvRow(ExportVariant variant) {
        boolean indexed = variant == ExportVariant.INDEXED;
        return String.join(",",
                benchmarkName,
                Integer.toString(H),
                Integer.toString(A),
                String.format(Locale.ROOT, "%.2f", s * 100),
                String.format(Locale.ROOT, "%.1f", qps_q1_h),
                String.format(Locale.ROOT, "%.1f", indexed ? qps_q1_v_optimized_index : qps_q1_v_optimized_no_index),
                String.format(Locale.ROOT, "%.1f", indexed ? qps_q1_v_api_index : qps_q1_v_api_no_index),
                String.format(Locale.ROOT, "%.1f", qps_q2_h),
                String.format(Locale.ROOT, "%.1f", indexed ? qps_q2_v_optimized_index : qps_q2_v_optimized_no_index),
                String.format(Locale.ROOT, "%.1f", indexed ? qps_q2_v_api_index : qps_q2_v_api_no_index),
                Long.toString(storage_h),
                Long.toString(indexed ? storage_v_index : storage_v)
        );
    }

    public String toTableRow(ExportVariant variant) {
        boolean indexed = variant == ExportVariant.INDEXED;
        return String.format(
                "| %15s | %9d | %4d | %6.2f | %8.1f | %8.1f | %8.1f | %8.1f | %8.1f | %8.1f | %9d | %15d |",
                benchmarkName,
                H,
                A,
                s * 100,
                qps_q1_h,
                indexed ? qps_q1_v_optimized_index : qps_q1_v_optimized_no_index,
                indexed ? qps_q1_v_api_index : qps_q1_v_api_no_index,
                qps_q2_h,
                indexed ? qps_q2_v_optimized_index : qps_q2_v_optimized_no_index,
                indexed ? qps_q2_v_api_index : qps_q2_v_api_no_index,
                storage_h,
                indexed ? storage_v_index : storage_v
        );
    }
}
