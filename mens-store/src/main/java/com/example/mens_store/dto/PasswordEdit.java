package com.example.mens_store.dto;

import com.example.mens_store.model.StrongPassword;
import jakarta.validation.constraints.*;

public record PasswordEdit(
    @NotBlank(message="Nhập mật khẩu hiện tại.") @Size(max=72,message="Mật khẩu quá dài.") String current,
    @StrongPassword String replacement,
    @NotBlank(message="Xác nhận mật khẩu mới.") @Size(max=72,message="Mật khẩu quá dài.") String confirmation
) {
    @Override public String toString() { return "PasswordEdit[protected]"; }
}
