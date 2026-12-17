package com.it3180hust.config;

public class JwtConstant {
    private static final String DEFAULT_SECRET = "chuoi_bi_mat_rat_dai_va_an_toan_danh_cho_it3180hust_jwt_token_2026";
    public static final String SECRET_KEY = resolveSecret();
    public static final String JWT_HEADER = "Authorization";

    private static String resolveSecret() {
        String env = System.getenv("JWT_SECRET");
        return (env != null && env.length() >= 32) ? env : DEFAULT_SECRET;
    }
}
