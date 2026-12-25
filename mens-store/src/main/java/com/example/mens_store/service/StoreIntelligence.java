package com.example.mens_store.service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** On-device unsupervised segmentation. Fit to current inventory, with no external API calls. */
@Service
@Transactional(readOnly=true)
public class StoreIntelligence {
    private final JdbcTemplate db;
    public StoreIntelligence(JdbcTemplate db) { this.db = db; }
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    public record Day(LocalDate date, long orders, long paidOrders, long paid, long refunds) {
        public long net() { return paid-refunds; }
    }
    public record Item(String sku, String name, int stock, long sold) {}
    public record Cluster(double stock, double sold, List<Item> members) {}

    // Match Dashboard: credit paid, completed orders by placement date. Debit by refund date.
    List<Day> days(LocalDate end) {
        var start = end.minusDays(59).atStartOfDay();
        var until = end.plusDays(1).atStartOfDay();
        return db.query("""
            SELECT d, SUM(n), SUM(paidCount), SUM(paid), SUM(refunds) FROM (
              SELECT DATE(thoi_gian_dat) d, COUNT(*) n, SUM(CASE WHEN trang_thai='HOAN_TAT' AND
                  trang_thai_thanh_toan='DA_THANH_TOAN' THEN 1 ELSE 0 END) paidCount,
                SUM(CASE WHEN trang_thai='HOAN_TAT' AND trang_thai_thanh_toan='DA_THANH_TOAN'
                    THEN tong_tien ELSE 0 END) paid, 0 refunds
              FROM don_hang WHERE thoi_gian_dat>=? AND thoi_gian_dat<? GROUP BY DATE(thoi_gian_dat)
              UNION ALL
              SELECT DATE(refunded_at), 0, 0, 0, SUM(amount) FROM ms_order_refunds
              WHERE refunded_at>=? AND refunded_at<? GROUP BY DATE(refunded_at)
            ) ledger GROUP BY d ORDER BY d
            """, (r,i) -> new Day(r.getDate(1).toLocalDate(), r.getLong(2), r.getLong(3),
                    r.getLong(4), r.getLong(5)), start,until,start,until);
    }
    public List<Map<String,Object>> dailyTotals(LocalDate end) {
        return days(end).stream().map(d -> Map.<String,Object>of(
            "ngay",d.date().toString(),"so_don",d.orders(),"don_da_thu_hoan_tat",d.paidOrders(),
            "da_thu",d.paid(),"da_hoan",d.refunds(),"doanh_thu_thuan",d.net())).toList();
    }

    private List<Item> stock(LocalDate end) {
        return db.query("""
            SELECT p.ma_san_pham,p.ten_san_pham,p.so_luong_ton,COALESCE(s.units,0)
            FROM san_pham p LEFT JOIN (
              SELECT c.san_pham_id,SUM(c.so_luong) AS units FROM chi_tiet_don_hang c
              JOIN don_hang o ON o.don_hang_id=c.don_hang_id
              WHERE o.trang_thai='HOAN_TAT' AND o.trang_thai_thanh_toan='DA_THANH_TOAN'
                AND o.thoi_gian_dat>=? AND o.thoi_gian_dat<? GROUP BY c.san_pham_id
            ) s ON s.san_pham_id=p.san_pham_id
            WHERE p.trang_thai=1 ORDER BY p.san_pham_id
            """, (r,i) -> new Item(r.getString(1), r.getString(2), r.getInt(3),r.getLong(4)),
            end.minusDays(29).atStartOfDay(), end.plusDays(1).atStartOfDay());
    }

    // Min-max scaling, deterministic farthest-first initialization, then Lloyd iterations.
    static List<Cluster> fit(List<Item> rows) {
        if (rows.isEmpty()) return List.of();
        var stocks = rows.stream().mapToDouble(Item::stock).summaryStatistics();
        var sales = rows.stream().mapToDouble(Item::sold).summaryStatistics();
        double sx = Math.max(1, stocks.getMax()-stocks.getMin());
        double sy = Math.max(1, sales.getMax()-sales.getMin());
        double[][] points = rows.stream().map(x -> new double[]{
            (x.stock()-stocks.getMin())/sx, (x.sold()-sales.getMin())/sy}).toArray(double[][]::new);
        List<double[]> centers = new ArrayList<>();
        centers.add(points[0].clone());
        while (centers.size() < 3) {
            double max = 0;
            double[] far = null;
            for (double[] p : points) {
                double nearest = centers.stream().mapToDouble(c -> distance(c,p)).min().orElseThrow();
                if (nearest > max) { max = nearest; far = p; }
            }
            if (far == null) break;
            centers.add(far.clone());
        }
        int[] labels = new int[points.length];
        Arrays.fill(labels,-1);
        for (int epoch=0; epoch<60; epoch++) {
            boolean changed = false;
            double[][] sums = new double[centers.size()][3];
            for (int i=0;i<points.length;i++) {
                int best = 0;
                for (int c=1;c<centers.size();c++)
                    if (distance(points[i],centers.get(c)) < distance(points[i],centers.get(best))) best = c;
                changed |= labels[i] != best;
                labels[i] = best;
                sums[best][0] += points[i][0];
                sums[best][1] += points[i][1];
                sums[best][2]++;
            }
            if (!changed) break;
            for (int c=0;c<centers.size();c++) {
                double[] s = sums[c];
                if (s[2]>0) centers.set(c,new double[]{s[0]/s[2],s[1]/s[2]});
            }
        }
        List<Cluster> result = new ArrayList<>();
        for (int c=0;c<centers.size();c++) {
            List<Item> group = new ArrayList<>();
            for (int i=0;i<labels.length;i++) if (labels[i]==c) group.add(rows.get(i));
            if (!group.isEmpty()) result.add(new Cluster(
                group.stream().mapToInt(Item::stock).average().orElseThrow(),
                group.stream().mapToLong(Item::sold).average().orElseThrow(),List.copyOf(group)));
        }
        result.sort(Comparator.comparingDouble(Cluster::stock));
        return result;
    }
    private static double distance(double[] a, double[] b) {
        double x=a[0]-b[0], y=a[1]-b[1];
        return x*x+y*y;
    }
    private static String money(long n) { return String.format(Locale.GERMANY,"%,d ₫",n); }
    private static String total(List<Day> days) {
        long paid=days.stream().mapToLong(Day::paid).sum(), refunded=days.stream().mapToLong(Day::refunds).sum();
        return days.stream().mapToLong(Day::paidOrders).sum()+" đơn hoàn tất đã thu tiền. Thu "+money(paid)
            +", hoàn "+money(refunded)+". Doanh thu thuần "+money(paid-refunded)+".";
    }
    public String report() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        LocalDate first = today.minusDays(29);
        var periods=days(today).stream().collect(Collectors.partitioningBy(d->d.date().isBefore(first)));
        var recent=periods.get(false);
        var previous=periods.get(true);
        long diff=recent.stream().mapToLong(Day::net).sum()-previous.stream().mapToLong(Day::net).sum();
        var items=stock(today);
        var groups=fit(items);
        StringBuilder out=new StringBuilder("BÁO CÁO AI NỘI BỘ  /  MENS STORE\n\n");
        out.append(first.format(DATE)).append(" – ").append(today.format(DATE)).append("\n").append(total(recent))
            .append("\n\n").append(today.minusDays(59).format(DATE)).append(" – ").append(first.minusDays(1).format(DATE))
            .append("\n").append(total(previous)).append("\nChênh lệch thuần giữa hai kỳ  ").append(money(diff))
            .append("\nGhi thu theo ngày đặt và trừ tiền theo ngày hoàn. Ngày hiện tại chưa kết thúc.\n\n")
            .append("PHÂN NHÓM SẢN PHẨM BẰNG K-MEANS\n")
            .append(items.size()).append(" mẫu đang kinh doanh · ").append(groups.size()).append(" nhóm\n")
            .append("Mô hình học từ tồn kho hiện tại và số lượng bán trong 30 ngày của đơn hoàn tất đã thu tiền, trước trả hàng.\n");
        boolean noSales = items.stream().noneMatch(p->p.sold()>0);
        if (noSales) out.append("Chưa có lượt bán đủ điều kiện. Phân nhóm chỉ dựa trên tồn kho, chưa thể kết luận về sức mua.\n");
        if (items.isEmpty()) out.append("Hãy kiểm tra danh mục sản phẩm đang bật.\n");
        double mean=items.stream().mapToInt(Item::stock).average().orElse(0);
        int index=0;
        for (Cluster g:groups) {
            out.append(String.format(Locale.forLanguageTag("vi-VN"),"\nNhóm %d · %d mẫu · bình quân tồn %.1f, bán %.1f mỗi mẫu\n",
                    ++index,g.members().size(),g.stock(),g.sold()));
            out.append(g.members().stream().sorted(Comparator.comparingLong(Item::sold).reversed())
                .limit(4).map(p->p.sku()+" · "+p.name()).collect(Collectors.joining("\n"))).append("\n");
            if (g.stock()==0 || g.stock()<g.sold()*0.5) out.append("Kiểm tra size sắp hết và thời gian nhập bổ sung.");
            else if (g.stock()>mean && g.sold()<g.stock()*0.25) out.append("Rà soát tồn theo size và thử trưng bày trước khi nhập thêm.");
            else out.append("Theo dõi lượng bán theo size trong tuần tới trước khi thay đổi kế hoạch nhập.");
            out.append("\n");
        }
        return out.toString();
    }
}
