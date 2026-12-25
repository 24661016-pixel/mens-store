package com.example.mens_store.model;

public record OrderLine(long productId, String productName, int quantity, long price, long subtotal, String size) {
    public String sizeLabel() { return SizeGuide.label(size); }
}
