package com.example.mens_store.controller;

import com.example.mens_store.service.MensSizeInventory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class MensSizeInventoryApiController {
    private final MensSizeInventory inventory;
    public MensSizeInventoryApiController(MensSizeInventory inventory) { this.inventory = inventory; }

    @GetMapping("/api/san-pham/{id}/ton-kho-size")
    public Map<String,Object> publicSizes(@PathVariable int id) {
        MensSizeInventory.StockView view;
        try { view = inventory.view(id); }
        catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
        if (!view.product().active()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("managed", view.managed());
        result.put("total", view.product().total());
        result.put("sizes", view.rows());
        return result;
    }
}
