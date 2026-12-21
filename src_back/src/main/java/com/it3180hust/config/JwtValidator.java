package com.it3180hust.config;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.SecretKey;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// đảm bảo bộ lọc thực hiện duy nhất một lần cho mỗi request gửi tới server
public class JwtValidator extends OncePerRequestFilter{

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
    throws ServletException, IOException {
        String jwt = request.getHeader(JwtConstant.JWT_HEADER);

        if (jwt != null && jwt.startsWith("Bearer ")) {
            jwt = jwt.substring(7).trim();
            try {
                SecretKey key = Keys.hmacShaKeyFor(JwtConstant.SECRET_KEY.getBytes());
                Claims claims = Jwts.parserBuilder().setSigningKey(key).build().parseClaimsJws(jwt).getBody();

                Object authoritiesClaim = claims.get("authorities");
                List<GrantedAuthority> auths = new ArrayList<>();

                if (authoritiesClaim != null && !"null".equals(String.valueOf(authoritiesClaim))) {
                    for (String rawRole : String.valueOf(authoritiesClaim).split(",")) {
                        String role = rawRole.trim().toUpperCase();
                        if (role.isEmpty()) continue;
                        if (!role.startsWith("ROLE_")) {
                            role = "ROLE_" + role;
                        }
                        auths.add(new SimpleGrantedAuthority(role));
                    }
                }

                String email = String.valueOf(claims.get("email"));
                Authentication authentication = new UsernamePasswordAuthenticationToken(email, null, auths);
                SecurityContextHolder.getContext().setAuthentication(authentication);

            } catch (Exception e) {
                // Clear context instead of throwing inside the filter before ExceptionTranslationFilter;
                // public routes continue normally and protected routes return a clean 401 Unauthorized.
                SecurityContextHolder.clearContext();
            }
        }

        filterChain.doFilter(request, response);
    }
}
