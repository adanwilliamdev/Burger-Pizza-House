package com.burgerpizzahouse.security;

import com.burgerpizzahouse.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Encerra a sessão web de quem foi desativado ou teve a senha trocada. Sem isto a sessão continuaria valendo até
 * expirar. Não é um bean, pelo mesmo motivo do {@link JwtAuthenticationFilter}.
 */
public class SessionRevocationFilter extends OncePerRequestFilter {

    private final UserRepository users;

    public SessionRevocationFilter(UserRepository users) {
        this.users = users;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.startsWith("/css/") || path.startsWith("/js/") || path.startsWith("/webjars/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppUserDetails details) {
            boolean valid = users.findById(details.getId())
                    .map(u -> u.isActive() && u.getTokenVersion() == details.getTokenVersion())
                    .orElse(false);
            if (!valid) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
            }
        }
        chain.doFilter(request, response);
    }
}
