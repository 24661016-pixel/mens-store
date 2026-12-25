package com.example.mens_store.entity;

import jakarta.persistence.*;

@Entity @Table(name="ms_admin_grant")
public class StaffGrant {
    @Id @Column(name="tai_khoan_id") private Long id;
    @MapsId @OneToOne(fetch=FetchType.LAZY) @JoinColumn(name="tai_khoan_id") private MemberRecord account;
    protected StaffGrant(){}
    public Long getId(){ return id; }
    public StaffGrant(MemberRecord account){ this.account=account; }
}
