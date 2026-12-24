package com.example.mens_store.dto;

import jakarta.validation.constraints.*;

public record ItemInput(
    @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{1,30}") String sku,
    @NotBlank @Size(max=150) String name,
    @NotNull @Positive Integer categoryId,
    @NotNull @Min(1) @Max(999999999999L) Long price,
    @Size(max=3000) String description,
    @NotNull Boolean featured,
    @NotNull Boolean active
) {}
