package com.example.mens_store.service;

import com.example.mens_store.config.CustomerPrincipal;
import com.example.mens_store.dto.*;
import com.example.mens_store.model.CustomerAccount;
import com.example.mens_store.repository.*;
import java.time.*;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountEditor {
    private final CustomerAccountRepository accounts;
    private final PasswordResetRepository tokens;
    private final PasswordEncoder encoder;
    private final JdbcTemplate db;

    public AccountEditor(CustomerAccountRepository accounts, PasswordResetRepository tokens,
                         PasswordEncoder encoder, JdbcTemplate db) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.encoder = encoder;
        this.db = db;
    }

    private CustomerAccount require(CustomerPrincipal actor, boolean lock) {
        var row = lock ? accounts.lockById(actor.accountId()) : accounts.findById(actor.accountId());
        return row.filter(a -> a.active() && a.passwordVersion() == actor.passwordVersion())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    public AccountEdit current(CustomerPrincipal actor) {
        var a = require(actor, false);
        return new AccountEdit(a.fullName(), a.address(), a.birthday());
    }

    @Transactional
    public void update(CustomerPrincipal actor, AccountEdit data) {
        var a = require(actor, true);
        db.update("UPDATE tai_khoan SET ho_ten=?,dia_chi=?,ngay_sinh=? WHERE tai_khoan_id=?",
                data.fullName(), data.address(), data.birthday(), a.id());
    }

    @Transactional
    public boolean changePassword(CustomerPrincipal actor, PasswordEdit input) {
        var a = require(actor, true);
        if (input.current().getBytes(StandardCharsets.UTF_8).length > 72 ||
                !encoder.matches(input.current(), a.passwordHash())) return false;
        if (!accounts.updatePassword(a.id(), encoder.encode(input.replacement())))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        tokens.invalidateAll(a.id(), LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")));
        return true;
    }
}
