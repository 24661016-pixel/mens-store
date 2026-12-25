package com.example.mens_store.controller;

import org.springframework.http.HttpStatus;
import com.example.mens_store.service.CollectionService;
import org.springframework.data.domain.Page;
import com.example.mens_store.model.Product;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import com.example.mens_store.repository.ShopRepository;

@Controller
public class ShopController {
    private final ShopRepository shop;
    private final com.example.mens_store.repository.CommentRepository comments;

    private final CollectionService catalog;

    public ShopController(CollectionService catalog, ShopRepository shop, com.example.mens_store.repository.CommentRepository comments) {
        this.catalog = catalog;
        this.shop = shop;
        this.comments = comments;
    }

    @GetMapping("/")
    public String home(Model model, Authentication authentication) {
        model.addAttribute("sanPhams", shop.allActive());
        model.addAttribute("danhMucs", shop.categories());
        model.addAttribute("loggedIn", authentication != null && authentication.isAuthenticated()
            && authentication.getAuthorities().stream().anyMatch(a -> "ROLE_CUSTOMER".equals(a.getAuthority())));
        return "home.mens";
    }

    @GetMapping("/san-pham")
    public String products(@RequestParam(required = false, name = "danh_muc") Integer category,
                           @RequestParam(required = false, name = "q") String q,
                           @RequestParam(required = false, name = "sap_xep") String sort,
                           @RequestParam(required = false) Long min,
                           @RequestParam(required = false) Long max,
                           @RequestParam(defaultValue = "0") int page,
                           Model model) {
        String term = q == null ? "" : q.strip();
        if (term.length() > 100) term = term.substring(0, 100);
        String order = sort == null || sort.isBlank() ? "noi-bat" : sort;
        boolean invalid = (min != null && min < 0) || (max != null && max < 0)
                || (min != null && max != null && min > max);
        if (invalid) model.addAttribute("priceError", "Giá phải từ 0 đồng và giá tối đa phải bằng hoặc lớn hơn giá tối thiểu.");
        Page<Product> result = invalid ? Page.empty() : catalog.browse(false, term, category, min, max, order, page);
        if (result.isEmpty() && result.getTotalPages() > 0)
            result = catalog.browse(false, term, category, min, max, order, result.getTotalPages()-1);
        model.addAttribute("result", result);
        model.addAttribute("products", result.getContent());
        model.addAttribute("selectedCategory", category);
        model.addAttribute("query", term);
        model.addAttribute("sort", order);
        model.addAttribute("min", min);
        model.addAttribute("max", max);
        return "products";
    }

    @GetMapping("/san-pham/{id}")
    public String detail(@PathVariable int id, Model model) {
        var product = shop.activeById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("product", product);
        model.addAttribute("related", catalog.related(product.categoryId(), id));
        model.addAttribute("sizeGuide", com.example.mens_store.model.SizeGuide.forProduct(product));
        model.addAttribute("comments", comments.publicForProduct(id));
        return "detail";
    }

    @GetMapping("/dang-nhap")
    public String login() {
        return "login";
    }
}
