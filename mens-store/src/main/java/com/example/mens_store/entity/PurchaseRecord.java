package com.example.mens_store.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.*;

@Entity @Table(name="don_hang")
public class PurchaseRecord {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="don_hang_id") private Long id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="tai_khoan_id") private MemberRecord customer;
    @Column(name="trang_thai") private String status;
    @Column(name="trang_thai_thanh_toan") private String paymentState;
    @Column(name="tong_tien") private long total;
    @Column(name="thoi_gian_dat") private LocalDateTime placed;
    // Lines are owned by the order. Neither product nor account is cascade-deleted.
    @OneToMany(mappedBy="orderRecord", cascade=CascadeType.PERSIST, orphanRemoval=true)
    private List<PurchaseLine> lines=new ArrayList<>();
}
