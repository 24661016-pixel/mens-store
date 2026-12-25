package com.example.mens_store.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.Map;

@ControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class StorefrontErrors {
    private Object failure(HttpServletRequest req, int code) {
        String reason = switch (code) {
            case 400 -> "Vui lòng kiểm tra lại dữ liệu vừa nhập.";
            case 403 -> "Bạn chưa có quyền truy cập trang này.";
            case 404 -> "Không tìm thấy trang bạn yêu cầu.";
            case 409 -> "Dữ liệu đã thay đổi hoặc đang được sử dụng.";
            case 413 -> "Tệp bạn chọn vượt quá dung lượng cho phép.";
            case 503 -> "Cửa hàng đang bận. Vui lòng thử lại sau.";
            default -> "Không thể xử lý yêu cầu này.";
        };
        if (req.getServletPath().startsWith("/api/"))
            return ResponseEntity.status(code).body(Map.of("error", reason));
        var page = new ModelAndView(code == 403 || code == 404 ? "error/" + code : "error/failure");
        page.setStatus(org.springframework.http.HttpStatusCode.valueOf(code));
        return page.addObject("status", code).addObject("reason",reason);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public Object status(ResponseStatusException e, HttpServletRequest request) {
        return failure(request, e.getStatusCode().value());
    }
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            MaxUploadSizeExceededException.class, DataAccessException.class, IllegalArgumentException.class})
    public Object input(Exception e, HttpServletRequest request) {
        return failure(request, e instanceof MaxUploadSizeExceededException ? 413 :
            e instanceof DataIntegrityViolationException ? 409 : e instanceof DataAccessException ? 503 : 400);
    }
}
