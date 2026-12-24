package com.example.mens_store.service;

import com.example.mens_store.dto.ProfileInput;
import com.example.mens_store.entity.StaffGrant;
import com.example.mens_store.model.StrongPasswordValidator;
import com.example.mens_store.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;

@Service
public class MemberSettings {
    private final MemberJpaRepository members;
    private final CustomerAccountRepository accounts;
    private final PasswordEncoder encoder;
    private final PasswordResetRepository resets;
    private final StaffRepository staff;
    private final JdbcTemplate jdbc;

    public MemberSettings(MemberJpaRepository members, CustomerAccountRepository accounts, PasswordEncoder encoder,
                          PasswordResetRepository resets, StaffRepository staff, JdbcTemplate jdbc){
        this.members=members; this.accounts=accounts; this.encoder=encoder;
        this.resets=resets; this.staff=staff; this.jdbc=jdbc;
    }
    private ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND);}

    @Transactional
    public void revise(long id,ProfileInput form){
        members.findById(id).orElseThrow(this::missing).revise(form.fullName(),form.address());
    }
    @Transactional
    public String change(long id,String current,String next,String confirm){
        if(!StrongPasswordValidator.isStrong(next)) return "Dùng ít nhất 8 ký tự, có chữ hoa, chữ thường, số và ký tự đặc biệt. Tối đa 72 byte, không có khoảng trắng.";
        if(!next.equals(confirm)) return "Mật khẩu nhập lại chưa khớp.";
        var record=accounts.lockById(id).orElseThrow(this::missing);
        if(current.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72 || !encoder.matches(current,record.passwordHash()))
            return "Mật khẩu hiện tại chưa đúng.";
        if(encoder.matches(next,record.passwordHash())) return "Hãy chọn mật khẩu khác mật khẩu cũ.";
        if(!accounts.updatePassword(id,encoder.encode(next))) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        resets.invalidateAll(id,LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")));
        return null;
    }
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
