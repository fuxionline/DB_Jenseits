package jenseits;

import java.util.Locale;

public class Benchmark{
    public String benchmarkName;
    public int H;
    public int A;
    public int S;
    public double s;
    public double qps_q1_h = 0;
    public double qps_q2_h = 0;
    public double qps_q1_v = 0;
    public double qps_q2_v = 0;
    public double qps_q1_v_optimized = 0;
    public double qps_q2_v_optimized = 0;
    public double qps_q1_v_api = 0;
    public double qps_q2_v_api = 0;
    public double qps_q1_v_api_optimized = 0;
    public double qps_q2_v_api_optimized = 0;
    public long storage_h = 0L;
    public long storage_v = 0L;

    public Benchmark(int H, int A, int i){
        this.H = H;
        this.A = A;
        this.s = 1 - Math.pow(2,-i);
        this.S = (int) Math.round(H * this.s);
        this.benchmarkName = String.format("B_%d_%d_%d", H, A, i);
    }

    public static String csvHeader() {
        return String.join(",",
                "benchmark",
                "H",
                "A",
                "sparsity_percent",
                "qps_q1_h",
                "qps_q1_v",
                "qps_q1_v_optimized",
                "qps_q1_v_api",
                "qps_q1_v_api_optimized",
                "qps_q2_h",
                "qps_q2_v",
                "qps_q2_v_optimized",
                "qps_q2_v_api",
                "qps_q2_v_api_optimized",
                "storage_h_bytes",
                "storage_v_bytes"
        );
    }

    public String toCsvRow() {
        return String.join(",",
                benchmarkName,
                Integer.toString(H),
                Integer.toString(A),
                String.format(Locale.ROOT, "%.2f", s * 100),
                String.format(Locale.ROOT, "%.1f", qps_q1_h),
                String.format(Locale.ROOT, "%.1f", qps_q1_v),
                String.format(Locale.ROOT, "%.1f", qps_q1_v_optimized),
                String.format(Locale.ROOT, "%.1f", qps_q1_v_api),
                String.format(Locale.ROOT, "%.1f", qps_q1_v_api_optimized),
                String.format(Locale.ROOT, "%.1f", qps_q2_h),
                String.format(Locale.ROOT, "%.1f", qps_q2_v),
                String.format(Locale.ROOT, "%.1f", qps_q2_v_optimized),
                String.format(Locale.ROOT, "%.1f", qps_q2_v_api),
                String.format(Locale.ROOT, "%.1f", qps_q2_v_api_optimized),
                Long.toString(storage_h),
                Long.toString(storage_v)
        );
    }

    @Override
    public String toString(){
        StringBuilder str = new StringBuilder();
        str.append(String.format("| %15s | %9d | %4d | %3.2f%% | %8.1f | %8.1f | %8.1f | %8.1f | %8.1f | %8.1f | %8.1f | %8.1f | %8.1f | %8.1f | %9d | %9d |", benchmarkName, H, A, s*100, qps_q1_h, qps_q1_v, qps_q1_v_optimized, qps_q1_v_api, qps_q1_v_api_optimized, qps_q2_h, qps_q2_v, qps_q2_v_optimized, qps_q2_v_api, qps_q2_v_api_optimized, storage_h, storage_v));
        str.append("\n");
        str.append("|").append("-".repeat(17)).append("|").append("-".repeat(11)).append("|").append("-".repeat(6)).append("|").append("-".repeat(8)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(10)).append("|").append("-".repeat(11)).append("|").append("-".repeat(11)).append("|");
        return str.toString();
    }
}
