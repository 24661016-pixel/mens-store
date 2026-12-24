package com.example.mens_store.service;

import java.text.Normalizer;
import java.util.Locale;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Read account data only for an order already authorized by the caller. */
@Service("mensTransferMemo")
public class MensTransferMemo {
    private static final String SUFFIX = " CHUYEN TIEN CHO MENSTORE";
    private static final int NAME_LIMIT = 50 - SUFFIX.length();
    private final JdbcTemplate jdbc;

    public MensTransferMemo(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String content(long orderId, String code, String checkoutName) {
        String profile = "";
        try {
            var names = jdbc.queryForList(
                "SELECT a.ho_ten FROM don_hang d JOIN tai_khoan a ON a.tai_khoan_id=d.tai_khoan_id " +
                "WHERE d.don_hang_id=? AND d.ma_don_hang=?",
                String.class, orderId, code);
            if (!names.isEmpty()) profile = names.get(0);
        } catch (DataAccessException unavailable) {
            // An unavailable profile must not block a previously authorized receipt.
            // Use the saved checkout name. Never log transfer or profile data.
        }
        return format(profile, checkoutName);
    }

    static String format(String profile, String checkoutName) {
        String name = asciiName(profile);
        if (name.isEmpty()) name = asciiName(checkoutName);
        if (name.isEmpty()) name = "KHACH";
        if (name.length() > NAME_LIMIT) {
            // Retain the given name at the end of a Vietnamese full name.
            String[] parts = name.split(" ");
            String last = parts[parts.length - 1];
            if (last.length() >= NAME_LIMIT) {
                name = last.substring(0, NAME_LIMIT);
            } else {
                StringBuilder initials = new StringBuilder();
                for (int i = 0; i < parts.length - 1 && initials.length() + last.length() + 2 <= NAME_LIMIT; i++) {
                    initials.append(parts[i].charAt(0));
                }
                name = initials.isEmpty() ? last : initials + " " + last;
            }
        }
        return name + SUFFIX;
    }

    private static String asciiName(String name) {
        if (name == null || name.contains("@")) return "";
        return Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toUpperCase(Locale.ROOT)
                .replace('Đ', 'D').replaceAll("[^A-Z]+", " ").trim();
    }
}
