package com.airtribe.taskmaster.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

// Reads the Bearer token and sets the logged-in user.
// The SSE endpoint also accepts ?access_token= because EventSource can't send headers.
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String AUTH_ERROR_ATTRIBUTE = "taskmaster.authError";
    static final String SSE_PATH = "/api/v1/notifications/stream";

    private final JwtService jwtService;
    private final TokenDenylistService denylist;

    public JwtAuthenticationFilter(JwtService jwtService, TokenDenylistService denylist) {
        this.jwtService = jwtService;
        this.denylist = denylist;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = resolveToken(request);
        if (token != null) {
            try {
                AuthUser user = jwtService.parse(token);
                if (denylist.isRevoked(user.tokenId())) {
                    request.setAttribute(AUTH_ERROR_ATTRIBUTE, "Token has been revoked (logged out)");
                } else {
                    var auth = new UsernamePasswordAuthenticationToken(user, null,
                            List.of(new SimpleGrantedAuthority("ROLE_USER")));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (JwtException | IllegalArgumentException e) {
                request.setAttribute(AUTH_ERROR_ATTRIBUTE, "Invalid or expired token");
            }
        }
        chain.doFilter(request, response);
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String value = header.substring(7).trim();
            return value.isEmpty() ? null : value;
        }
        if (SSE_PATH.equals(request.getRequestURI())) {
            String param = request.getParameter("access_token");
            return param == null || param.isBlank() ? null : param;
        }
        return null;
    }
}
