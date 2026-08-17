package com.capstone.campus_facility_management.config;

import com.capstone.campus_facility_management.utils.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * JWT authentication filter — runs once per request.
 * Reads "Authorization: Bearer <token>", validates it,
 * and populates SecurityContext so @PreAuthorize / hasRole() works.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    /** Request attribute holding {@link UUID} of the authenticated user (from JWT claim). */
    public static final String JWT_USER_ID_ATTRIBUTE = "jwt_user_id";

@Autowired
    private  JwtUtil jwtUtil;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        String token = null;

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            // Ưu tiên Authorization header (Swagger, Postman, ...)
            token = authHeader.substring(7);
        } else if (request.getCookies() != null) {
            // Fallback: đọc từ HttpOnly Cookie (Browser client)
            for (jakarta.servlet.http.Cookie cookie : request.getCookies()) {
                if ("accessToken".equals(cookie.getName())) {
                    token = cookie.getValue();
                    break;
                }
            }
        }

        if (token == null) {
            filterChain.doFilter(request, response);
            return;
        }

        if (!jwtUtil.isTokenValid(token)) {
            filterChain.doFilter(request, response);
            return;
        }

        String email = jwtUtil.extractEmail(token);
        String role = jwtUtil.extractRole(token); // e.g. "ADMIN", "USER"
        String scope = jwtUtil.extractScope(token); // e.g. "onboarding" or null

        // Onboarding-scoped tokens may only reach specific auth paths.
        // /auth/me and /auth/me/password require scope "full".
        if ("onboarding".equals(scope)) {
            String uri = request.getRequestURI();
            boolean allowed = uri.equals("/api/v1/auth/complete-setup")
                    || uri.equals("/api/v1/auth/login")
                    || uri.equals("/api/v1/auth/logout")
                    || uri.equals("/api/v1/auth/refresh");
            if (!allowed) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
        }

        try {
            UUID userId = jwtUtil.extractUserId(token);
            request.setAttribute(JWT_USER_ID_ATTRIBUTE, userId);
        } catch (Exception ignored) {
            // Access tokens without userId claim — controllers that need id must reject
        }

        if (email != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            String normalizedRole = role.toUpperCase();
            String grantedRole = "ROLE_" + normalizedRole;
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    email,
                    null,
                    List.of(
                            new SimpleGrantedAuthority(grantedRole),
                            new SimpleGrantedAuthority(normalizedRole)));
            // Store both request details and scope so controllers can read it
            auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            // Lưu scope vào request attribute thay thế
            request.setAttribute("jwt_scope", scope != null ? scope : "");
            SecurityContextHolder.getContext().setAuthentication(auth);
        }

        filterChain.doFilter(request, response);
    }
}
