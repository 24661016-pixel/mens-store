package com.example.mens_store.service;

import com.example.mens_store.model.Product;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProductSearchTest {
    private Product p(int id,String sku,String name,String group,String description){
        return new Product(id,sku,name,1,group,description,"","",100,1,false,true);
    }
    private final Product tee=p(2,"SP002","Áo thun nam Oversize đen","Áo thun","Cotton thoáng mát");
    private final Product shirt=p(5,"SP005","Sơ mi Oxford trắng","Sơ mi","Có thể phối với áo thun");
    private final Product cap=p(19,"SP019","Nón lưỡi trai","Phụ kiện","Vải cotton");
    private final List<Product> list=List.of(tee,shirt,cap);
    @Test void matchesVietnameseAndSeparateWords(){
        assertEquals(List.of(tee),ProductSearch.filter(list,"  ĐEN  ao  thun "));
        assertEquals(List.of(shirt),ProductSearch.filter(list,"so mi trang"));
        assertEquals(List.of(shirt),ProductSearch.filter(list,"Áo sơ mi"));
        assertEquals(List.of(tee),ProductSearch.filter(list,"áo thun"));
        assertEquals(List.of(cap),ProductSearch.filter(list,"phu kien"));
    }
    @Test void acceptsStockCodesAndPreservesSort(){
        assertEquals(List.of(tee),ProductSearch.filter(list,"sp-002"));
        assertEquals(List.of(tee,shirt),ProductSearch.filter(list,"SP00"));
        assertEquals(list,ProductSearch.filter(list,"  "));
        assertEquals(List.of(tee,cap),ProductSearch.filter(list,"cotton"));
    }
    @Test void respectsScopeAndTreatsInputAsText(){
        assertTrue(ProductSearch.filter(List.of(tee),"SP005").isEmpty());
        assertTrue(ProductSearch.filter(list,"%_").isEmpty());
        assertTrue(ProductSearch.filter(list,"không có sản phẩm").isEmpty());
    }
}
