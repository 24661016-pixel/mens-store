package com.example.mens_store.dto;

import com.example.mens_store.model.ValidBirthday;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

public record AccountEdit(
    @NotBlank(message="Vui lòng nhập họ tên.")
    @Size(min=2,max=100,message="Nhập họ tên từ 2 đến 100 ký tự.")
    @Pattern(regexp="^[\\p{L}\\p{M} .'-]+$",message="Vui lòng kiểm tra lại họ tên.") String fullName,
    @NotBlank(message="Vui lòng nhập địa chỉ.")
    @Size(min=5,max=255,message="Địa chỉ cần từ 5 đến 255 ký tự.") String address,
    @ValidBirthday @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate birthday
) {
    public AccountEdit {
        fullName = fullName == null ? "" : fullName.strip();
        address = address == null ? "" : address.strip();
    }
}
