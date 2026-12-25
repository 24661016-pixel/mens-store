package com.example.mens_store.model;

public record CartItem(Product product, int quantity, String size) {
    public CartItem(Product product, int quantity) { this(product, quantity, ""); }
    public long subtotal() { return Math.multiplyExact(product.price(), quantity); }
    public String sizeLabel() { return SizeGuide.label(size); }
    public java.util.List<String> sizeOptions() { return SizeGuide.forProduct(product).options(); }
    public boolean sizeValid() { return sizeOptions().contains(size); }
}
