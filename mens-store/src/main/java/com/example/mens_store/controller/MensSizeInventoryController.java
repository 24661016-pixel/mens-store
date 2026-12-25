package com.example.mens_store.controller;

import com.example.mens_store.service.MensSizeInventory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.Map;

@Controller
@RequestMapping("/quan-tri/ton-kho-size")
public class MensSizeInventoryController {
    private final MensSizeInventory inventory;
    public MensSizeInventoryController(MensSizeInventory inventory) { this.inventory = inventory; }

    @GetMapping
    public String list(Model model) {
        var products = inventory.products();
        model.addAttribute("products", products);
        model.addAttribute("stockBySize", inventory.sizeOverview());
        model.addAttribute("productCount", products.size());
        model.addAttribute("totalStock", products.stream().mapToLong(MensSizeInventory.ProductRow::total).sum());
        model.addAttribute("lowStockCount", products.stream().filter(p -> p.total() <= 10).count());
        return "admin/size-inventory";
    }

    @GetMapping("/{id}")
    public String edit(@PathVariable int id, Model model) {
        try {
            model.addAttribute("stock", inventory.view(id));
            model.addAttribute("auditHistory", inventory.history(id));
        }
        catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
        return "admin/size-inventory-edit";
    }

    /** Admin-only stock JSON; inactive products must remain inspectable. */
    @GetMapping("/{id}/du-lieu")
    @ResponseBody
    public Map<String, Object> details(@PathVariable int id) {
        try {
            var stock = inventory.view(id);
            return Map.of("managed", stock.managed(), "total", stock.product().total(), "sizes", stock.rows());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping("/{id}/luu")
    public String save(@PathVariable int id, @RequestParam Map<String,String> request,
                       @RequestParam(required=false) String reason, Principal principal,
                       RedirectAttributes flash) {
        try {
            inventory.update(id, request, reason, principal == null ? "admin" : principal.getName());
            flash.addFlashAttribute("message", "Đã cập nhật tồn kho cho từng size.");
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/quan-tri/ton-kho-size/" + id;
    }
}
