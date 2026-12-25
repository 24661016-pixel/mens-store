package com.example.mens_store.service;

import com.example.mens_store.entity.StaffGrant;
import com.example.mens_store.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;

@Service
public class MemberSettings {
    private final MemberJpaRepository members;
    private final CustomerAccountRepository accounts;
    private final PasswordResetRepository resets;
    private final StaffRepository staff;
    private final JdbcTemplate jdbc;

    public MemberSettings(MemberJpaRepository members, CustomerAccountRepository accounts, PasswordResetRepository resets, StaffRepository staff, JdbcTemplate jdbc){
        this.members=members; this.accounts=accounts;
        this.resets=resets; this.staff=staff; this.jdbc=jdbc;
    }
    private ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND);}

    @Transactional
    public void assign(long id,boolean grant){
        var account=accounts.lockById(id).orElseThrow(this::missing);
        if(grant && !account.active()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if(grant==staff.existsById(id)) return;
        if(grant) staff.save(new StaffGrant(members.findById(id).orElseThrow(this::missing)));
        else staff.deleteById(id);
        // CustomerSessionFilter rejects previous sessions immediately, including previous admin sessions.
        jdbc.update("update tai_khoan set mat_khau_version=mat_khau_version+1 where tai_khoan_id=?",id);
        resets.invalidateAll(id,LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")));
    }
}
