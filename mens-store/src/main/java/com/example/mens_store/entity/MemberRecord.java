package com.example.mens_store.entity;

import jakarta.persistence.*;

@Entity @Table(name="tai_khoan")
public class MemberRecord {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="tai_khoan_id") private Long id;
    @Column(name="ho_ten") private String name;
    @Column(name="dia_chi") private String address;
    @Column(name="trang_thai") private boolean active;
    public Long getId(){ return id; }
    public boolean isActive(){ return active; }
    public void revise(String name,String address){
        this.name=name.strip();
        this.address=address.strip();
    }
}
