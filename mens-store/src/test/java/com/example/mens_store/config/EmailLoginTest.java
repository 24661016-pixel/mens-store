package com.example.mens_store.config;

import com.example.mens_store.model.CustomerAccount;
import com.example.mens_store.repository.CustomerAccountRepository;
import com.example.mens_store.service.CustomerAccountService;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.time.LocalDateTime;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailLoginTest {
    private CustomerAccountRepository repository;
    private CustomerAccountService customers;
    private UserDetailsService users;
    private BCryptPasswordEncoder encoder;
    private CustomerAccount account;

    @BeforeEach
    void setUp() {
        repository = mock(CustomerAccountRepository.class);
        encoder = new BCryptPasswordEncoder(4);
        customers = new CustomerAccountService(repository, encoder, mock(Validator.class), "admin");
        users = new SecurityConfig().userDetailsService("admin", "AdminTest!123", encoder, customers);
        account = new CustomerAccount(42, "Test Customer", "customer@gmail.com", "0901234567",
                encoder.encode("CustomerTest!123"), true, LocalDateTime.now(), "Test address", null, 0);
        when(repository.findByEmail(account.email())).thenReturn(Optional.of(account));
        when(repository.findById(account.id())).thenReturn(Optional.of(account));
    }

    @Test
    void emailFindsOriginalAccountAndPassword() {
        var user = assertInstanceOf(CustomerPrincipal.class,
                users.loadUserByUsername(" CUSTOMER@gmail.com "));
        assertEquals(42L, user.accountId());
        assertEquals("customer@gmail.com", user.getUsername());
        assertTrue(user.isEnabled());
        assertTrue(encoder.matches("CustomerTest!123", user.getPassword()));
        assertFalse(encoder.matches("wrong", user.getPassword()));
        var auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        assertEquals(account, customers.findAuthenticatedAccount(auth).orElseThrow());
    }

    @Test
    void phoneAndUnknownEmailAreRejected() {
        assertThrows(UsernameNotFoundException.class, () -> users.loadUserByUsername("0901234567"));
        assertThrows(UsernameNotFoundException.class, () -> users.loadUserByUsername("missing@gmail.com"));
        verify(repository, never()).findByPhone(anyString());
    }

    @Test
    void adminUsernameStillWorks() {
        var admin = users.loadUserByUsername("admin");
        assertTrue(encoder.matches("AdminTest!123", admin.getPassword()));
        assertTrue(admin.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
    }

    @Test
    void disabledAccountAndChangedEmailInvalidateSessionLookup() {
        var principal = new CustomerPrincipal(account);
        var auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        var disabled = new CustomerAccount(account.id(), account.fullName(), account.email(), account.phone(),
                account.passwordHash(), false, account.createdAt(), account.address(), account.birthday(), 1);
        when(repository.findById(account.id())).thenReturn(Optional.of(disabled));
        assertTrue(customers.findAuthenticatedAccount(auth).isEmpty());
        when(repository.findByEmail(account.email())).thenReturn(Optional.of(disabled));
        assertFalse(users.loadUserByUsername(account.email()).isEnabled());
        var renamed = new CustomerAccount(account.id(), account.fullName(), "new@gmail.com", account.phone(),
                account.passwordHash(), true, account.createdAt(), account.address(), account.birthday(), 1);
        when(repository.findById(account.id())).thenReturn(Optional.of(renamed));
        assertTrue(customers.findAuthenticatedAccount(auth).isEmpty());
    }
}
