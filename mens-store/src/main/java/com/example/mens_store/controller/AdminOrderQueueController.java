package com.example.mens_store.controller;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Read-only management queue. Order state changes stay on the existing detail page. */
@Controller
@RequestMapping("/quan-tri/don-hang")
public class AdminOrderQueueController {
    private static final int PAGE_SIZE = 25;
    private static final LinkedHashMap<String, String> STATUSES = new LinkedHashMap<>();
    static {
        STATUSES.put("CHO_XAC_NHAN", "Chờ xác nhận");
        STATUSES.put("DA_XAC_NHAN", "Đã xác nhận");
        STATUSES.put("DANG_GIAO", "Đang giao hàng");
        STATUSES.put("HOAN_TAT", "Hoàn tất");
        STATUSES.put("DA_HUY", "Đã hủy");
    }

    public record StatusTab(String code, String label, long count) {}
    public record OrderRow(long id, String code, String customerName, String phone,
                           LocalDateTime createdAt, long total, String status) {}
    private record StatusCount(String code, long count) {}

    private final JdbcTemplate jdbc;
    public AdminOrderQueueController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping
    public String index(@RequestParam(name="status", defaultValue="") String rawStatus,
                        @RequestParam(name="q", defaultValue="") String rawKeyword,
                        @RequestParam(name="page", defaultValue="1") int requestedPage,
                        Model model) {
        // Only known statuses are accepted; input is never interpolated into SQL.
        String active = STATUSES.containsKey(rawStatus) ? rawStatus : "";
        String keyword = rawKeyword == null ? "" : rawKeyword.strip();
        if (keyword.length() > 64) keyword = keyword.substring(0, 64);

        List<StatusCount> grouped = jdbc.query(
            "SELECT trang_thai, COUNT(*) AS total FROM don_hang GROUP BY trang_thai",
            (rs, n) -> new StatusCount(rs.getString("trang_thai"), rs.getLong("total")));
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String code : STATUSES.keySet()) counts.put(code, 0L);
        long overallCount = 0;
        for (StatusCount stat : grouped) {
            overallCount += stat.count();
            if (counts.containsKey(stat.code())) counts.put(stat.code(), stat.count());
        }
        List<StatusTab> tabs = new ArrayList<>();
        tabs.add(new StatusTab("", "Tất cả", overallCount));
        STATUSES.forEach((code, label) -> tabs.add(new StatusTab(code, label, counts.get(code))));

        StringBuilder filter = new StringBuilder(" WHERE 1=1");
        List<Object> arguments = new ArrayList<>();
        if (!active.isEmpty()) {
            filter.append(" AND trang_thai=?");
            arguments.add(active);
        }
        if (!keyword.isEmpty()) {
            filter.append(" AND (LOCATE(?, ma_don_hang)>0 OR LOCATE(?, sdt_nguoi_nhan)>0 OR LOCATE(?, ten_nguoi_nhan)>0)");
            arguments.add(keyword);
            arguments.add(keyword);
            arguments.add(keyword);
        }

        Long found = jdbc.queryForObject(
            "SELECT COUNT(*) FROM don_hang" + filter, Long.class, arguments.toArray());
        long totalMatches = found == null ? 0L : found;
        long pages = Math.max(1L, (totalMatches + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = (int) Math.max(1L, Math.min(pages, Math.max(1L, requestedPage)));
        List<Object> rowArguments = new ArrayList<>(arguments);
        rowArguments.add(PAGE_SIZE);
        rowArguments.add((page - 1) * PAGE_SIZE);

        List<OrderRow> orders = jdbc.query(
            "SELECT don_hang_id, ma_don_hang, ten_nguoi_nhan, sdt_nguoi_nhan, "
            + "thoi_gian_dat, tong_tien, trang_thai FROM don_hang" + filter
            + " ORDER BY thoi_gian_dat DESC, don_hang_id DESC LIMIT ? OFFSET ?",
            (rs, n) -> new OrderRow(rs.getLong("don_hang_id"),
                rs.getString("ma_don_hang"), rs.getString("ten_nguoi_nhan"),
                rs.getString("sdt_nguoi_nhan"),
                rs.getObject("thoi_gian_dat", LocalDateTime.class),
                rs.getLong("tong_tien"), rs.getString("trang_thai")),
            rowArguments.toArray());

        model.addAttribute("statusTabs", tabs);
        model.addAttribute("statusLabels", STATUSES);
        model.addAttribute("activeStatus", active);
        model.addAttribute("keyword", keyword);
        model.addAttribute("orders", orders);
        model.addAttribute("page", page);
        model.addAttribute("pages", pages);
        model.addAttribute("matchedOrders", totalMatches);
        return "admin/order-queue";
    }
}
