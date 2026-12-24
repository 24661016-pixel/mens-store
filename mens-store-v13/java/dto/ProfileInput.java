package com.example.mens_store.dto;

import jakarta.validation.constraints.*;

public record ProfileInput(
    @NotBlank(message="Nhập họ tên.") @Size(max=120,message="Tên quá dài.") String fullName,
    @NotNull @Size(max=255,message="Địa chỉ quá dài.") String address
) {}
