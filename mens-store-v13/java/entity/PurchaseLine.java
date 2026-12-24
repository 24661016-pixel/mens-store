package com.example.mens_store.entity;

import jakarta.persistence.*;

@Entity @Table(name="chi_tiet_don_hang")
public class PurchaseLine {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="chi_tiet_don_hang_id") private Long id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="don_hang_id") private PurchaseRecord orderRecord;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="san_pham_id") private CatalogItem item;
    @Column(name="so_luong") private int quantity;
    @Column(name="thanh_tien") private long subtotal;
}
