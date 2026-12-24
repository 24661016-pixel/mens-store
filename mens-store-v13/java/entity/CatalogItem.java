package com.example.mens_store.entity;

import jakarta.persistence.*;
import com.example.mens_store.model.Product;
import com.example.mens_store.dto.ItemInput;
import org.hibernate.annotations.DynamicUpdate;

@Entity @Table(name="san_pham") @DynamicUpdate
public class CatalogItem {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="san_pham_id") private Integer id;
    @Column(name="ma_san_pham") private String sku;
    @Column(name="ten_san_pham") private String name;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="danh_muc_id") private CatalogGroup category;
    @Column(name="mo_ta") private String description;
    @Column(name="thong_so") private String specs;
    @Column(name="hinh_anh") private String image = "/images/products/default.svg";
    @Column(name="gia_ban") private long price;
    @Column(name="so_luong_ton") private int stock;
    @Column(name="noi_bat") private boolean featured;
    @Column(name="trang_thai") private boolean active;

    public void setDetails(ItemInput input, CatalogGroup group){
        name=input.name().strip();
        sku=input.sku().strip().toUpperCase(java.util.Locale.ROOT);
        price=input.price();
        description=input.description();
        category=group;
        featured=input.featured();
        active=input.active();
    }
    public void archive(){ active=false; }
    public Product view(){
        return new Product(id, sku, name, category.getId(), category.getName(), description, specs,
            image==null||image.isBlank()?"/images/products/default.svg":image, price, stock, featured, active);
    }
}
