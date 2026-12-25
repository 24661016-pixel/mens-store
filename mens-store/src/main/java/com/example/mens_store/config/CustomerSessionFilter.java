package com.example.mens_store.config;

import com.example.mens_store.repository.CustomerAccountRepository;
import com.example.mens_store.service.CustomerAccountService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

/** Bảo vệ hồ sơ, giỏ và đơn MENS STORE khi mật khẩu, trạng thái hoặc email đăng nhập thay đổi. */
public final class CustomerSessionFilter extends OncePerRequestFilter {
    private final CustomerAccountRepository accounts;
    public CustomerSessionFilter(CustomerAccountRepository accounts) { this.accounts = accounts; }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/assets/") || path.startsWith("/images/") || path.startsWith("/uploads/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof CustomerPrincipal principal) {
            boolean valid = accounts.authState(principal.accountId()).map(state ->
                state.active() && state.passwordVersion() == principal.passwordVersion()
                    && CustomerAccountService.normalizeEmail(state.email()).equals(principal.getUsername())).orElse(false);
            if (!valid) {
                SecurityContextHolder.clearContext();
                var session = request.getSession(false);
                if (session != null) session.invalidate();
                String path = request.getRequestURI().substring(request.getContextPath().length());
                boolean shopping = path.equals("/") || path.equals("/san-pham") || path.startsWith("/san-pham/")
                    || path.equals("/gio-hang") || path.startsWith("/gio-hang/")
                    || path.equals("/api/gio-hang") || path.startsWith("/api/gio-hang/")
                    || path.equals("/dat-hang") || path.startsWith("/dat-hang/");
                if (shopping && ("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()))) {
                    chain.doFilter(request, response);
                    return;
                }
                if (shopping && !path.startsWith("/api/") && !path.startsWith("/san-pham/")) {
                    response.sendRedirect(request.getContextPath() + "/gio-hang?phien-het-han");
                    return;
                }
                if (path.startsWith("/api/")) {
                    response.setStatus(401);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"error\":\"Phiên đăng nhập đã hết hiệu lực. Vui lòng đăng nhập lại.\"}");
                } else response.sendRedirect(request.getContextPath() + "/tai-khoan/dang-nhap?expired");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
