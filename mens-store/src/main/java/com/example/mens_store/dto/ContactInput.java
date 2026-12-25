package com.example.mens_store.dto;

import jakarta.validation.constraints.*;

public record ContactInput(
    @NotBlank(message="Nhập họ tên.") @Size(max=100,message="Tối đa 100 ký tự.") String name,
    @NotBlank(message="Nhập email.") @Email(message="Email chưa đúng định dạng.") @Size(max=190,message="Email quá dài.") String email,
    @NotBlank(message="Nhập câu hỏi của bạn.") @Size(max=1500,message="Tối đa 1.500 ký tự.") String message
) {}
