package com.example.mens_store.model;

/** A saved line is a product plus its chosen size. Empty size is legacy only. */
public record CartKey(int productId, String size) implements java.io.Serializable {
    public CartKey { size = size == null ? "" : size.trim(); }
}
