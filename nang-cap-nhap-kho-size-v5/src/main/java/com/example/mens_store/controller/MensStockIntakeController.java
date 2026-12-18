package com.example.mens_store.controller;

import com.example.mens_store.service.MensSizeInventory;
import com.example.mens_store.service.MensStockIntakeGuard;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Single product-size intake screen; does not change order quantities. */
@Controller
@RequestMapping("/quan-tri/nhap-kho")
public class MensStockIntakeController {
    public record OrderCounts(long processing, long completed, long canceled) {
        public static OrderCounts empty() { return new OrderCounts(0, 0, 0); }
    }
    public record Item(MensSizeInventory.ProductRow product, boolean managed,
                       List<MensSizeInventory.SizeRow> sizes, long sizeSum,
                       boolean mismatch, OrderCounts ordered) {}

    private final MensSizeInventory inventory;
    private final MensStockIntakeGuard guarded;
    private final JdbcTemplate jdbc;

    public MensStockIntakeController(MensSizeInventory inventory,
                                    MensStockIntakeGuard guarded,
                                    JdbcTemplate jdbc) {
        this.inventory = inventory;
        this.guarded = guarded;
        this.jdbc = jdbc;
    }

    private Map<Integer, OrderCounts> orderCounts() {
        Map<Integer, OrderCounts> result = new HashMap<>();
        jdbc.query("SELECT ct.san_pham_id, " +
            "COALESCE(SUM(CASE WHEN dh.trang_thai IN ('CHO_XAC_NHAN','DA_XAC_NHAN','DANG_GIAO') THEN ct.so_luong ELSE 0 END),0), " +
            "COALESCE(SUM(CASE WHEN dh.trang_thai='HOAN_TAT' THEN ct.so_luong ELSE 0 END),0), " +
            "COALESCE(SUM(CASE WHEN dh.trang_thai='DA_HUY' THEN ct.so_luong ELSE 0 END),0) " +
            "FROM chi_tiet_don_hang ct JOIN don_hang dh ON dh.don_hang_id=ct.don_hang_id " +
            "GROUP BY ct.san_pham_id", (RowCallbackHandler) rs ->
            result.put(rs.getInt(1), new OrderCounts(rs.getLong(2), rs.getLong(3), rs.getLong(4))));
        return result;
    }

    @GetMapping
    public String page(Model model, @RequestParam(required = false) Integer focus) {
        var products = inventory.products();
        var bySize = inventory.sizeOverview();
        var orders = orderCounts();
        List<Item> rows = new ArrayList<>();
        long unallocated = 0, mismatches = 0, aggregate = 0;
        for (var product : products) {
            var saved = bySize.get(product.id());
            boolean managed = saved != null && !saved.isEmpty();
            Map<String, Integer> counts = new HashMap<>();
            if (managed) for (var size : saved) counts.put(size.code(), size.quantity());
            var allowed = MensSizeInventory.sizesFor(product);
            List<MensSizeInventory.SizeRow> sizes = new ArrayList<>();
            for (String code : allowed)
                sizes.add(new MensSizeInventory.SizeRow(code, MensSizeInventory.label(code),
                        counts.getOrDefault(code, 0)));
            long sizeSum = managed ? saved.stream().mapToLong(MensSizeInventory.SizeRow::quantity).sum() : 0;
            boolean unexpected = managed && saved.stream().anyMatch(s -> !allowed.contains(s.code()));
            boolean mismatch = managed && (sizeSum != product.total() || unexpected);
            if (!managed) unallocated++;
            if (mismatch) mismatches++;
            aggregate += product.total();
            rows.add(new Item(product, managed, List.copyOf(sizes), sizeSum,
                    mismatch, orders.getOrDefault(product.id(), OrderCounts.empty())));
        }
        model.addAttribute("items", rows);
        model.addAttribute("totalProducts", rows.size());
        model.addAttribute("totalStock", aggregate);
        model.addAttribute("unallocated", unallocated);
        model.addAttribute("mismatches", mismatches);
        model.addAttribute("focus", focus);
        return "admin/stock-intake";
    }

    @PostMapping("/{id}/luu")
    public String save(@PathVariable int id, @RequestParam Map<String, String> request,
                       @RequestParam(required = false) String reason,
                       Principal principal, RedirectAttributes flash) {
        try {
            guarded.apply(id, request, reason,
                    principal == null ? "admin" : principal.getName());
            flash.addFlashAttribute("message", "Đã lưu tồn kho từng size của sản phẩm. Tổng tồn đã được đồng bộ.");
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/quan-tri/nhap-kho?focus=" + id + "#product-" + id;
    }
}
