package com.example.mens_store.entity;

import jakarta.persistence.*;

@Entity @Table(name="danh_muc")
public class CatalogGroup {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="danh_muc_id") private Integer id;
    @Column(name="ten_danh_muc") private String name;
    @Column(name="trang_thai") private boolean active;
    public Integer getId(){ return id; }
    public String getName(){ return name; }
}
