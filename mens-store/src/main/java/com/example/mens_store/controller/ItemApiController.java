package com.example.mens_store.controller;

import com.example.mens_store.service.CollectionService;
import com.example.mens_store.model.Product;
import com.example.mens_store.dto.ItemInput;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class ItemApiController {
    private final CollectionService catalog;
    public ItemApiController(CollectionService catalog){ this.catalog=catalog; }

    @GetMapping("/csrf")
    public ResponseEntity<?> csrf(CsrfToken csrf){
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
            .body(Map.of("token",csrf.getToken(),"header",csrf.getHeaderName()));
    }
    @GetMapping("/products")
    public ResponseEntity<?> list(@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="") String q, @RequestParam(required=false) Integer category,
            @RequestParam(defaultValue="moi") String sort){
        var result=catalog.browse(true,q,category,null,null,sort,page);
        return ResponseEntity.ok(Map.of("items",result.getContent(),"page",result.getNumber(),
            "total",result.getTotalElements(),"pages",result.getTotalPages()));
    }
    @GetMapping("/products/{id}")
    public ResponseEntity<Product> get(@PathVariable int id){ return ResponseEntity.ok(catalog.one(id)); }

    @PostMapping("/products")
    public ResponseEntity<Product> create(@Valid @RequestBody ItemInput input){
        var product=catalog.save(null,input);
        return ResponseEntity.created(URI.create("/api/v1/products/"+product.id())).body(product);
    }
    @PutMapping("/products/{id}")
    public ResponseEntity<Product> update(@PathVariable int id,@Valid @RequestBody ItemInput input){
        return ResponseEntity.ok(catalog.save(id,input));
    }
    @DeleteMapping("/products/{id}")
    public ResponseEntity<?> delete(@PathVariable int id){
        catalog.remove(id);
        return ResponseEntity.ok(Map.of("id",id,"active",false));
    }
}
