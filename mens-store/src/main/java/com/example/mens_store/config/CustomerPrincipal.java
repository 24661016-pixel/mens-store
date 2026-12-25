package com.example.mens_store.config;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;
import com.example.mens_store.model.CustomerAccount;
import com.example.mens_store.service.CustomerAccountService;

/** Phiên đăng nhập của khách MENS STORE, liên kết giỏ hàng và đơn mua với tài khoản. */
public final class CustomerPrincipal extends User {
    private static final long serialVersionUID = 1L;
    private final long accountId;
    private final int passwordVersion;

    public CustomerPrincipal(CustomerAccount account) { this(account,false); }

    public CustomerPrincipal(CustomerAccount account, boolean staff) {
        super(CustomerAccountService.normalizeEmail(account.email()), account.passwordHash(), account.active(), true, true, true,
            AuthorityUtils.createAuthorityList(staff
                ? new String[]{"ROLE_CUSTOMER","ROLE_USER","ROLE_ADMIN"}
                : new String[]{"ROLE_CUSTOMER","ROLE_USER"}));
        this.accountId = account.id();
        this.passwordVersion = account.passwordVersion();
    }

    public long accountId() { return accountId; }
    public int passwordVersion() { return passwordVersion; }
}
// MS_STUDIO_V13
