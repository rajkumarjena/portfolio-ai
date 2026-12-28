package com.artech.portfolio.auth.security;

import com.artech.portfolio.credential.service.VaultSession;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Signs the user out after 5 minutes without real user activity.
 *
 * <p>The HTTP session timeout alone is not enough: the open pages poll the
 * maintenance and vault status endpoints every few seconds, and every poll
 * reaches the server with the session cookie, so the container keeps sliding
 * the session expiry forward. This filter keeps its own "last user activity"
 * timestamp, ignores the background status polls and static assets, and
 * invalidates the session (and wipes the Credential Vault key) when the
 * timestamp is older than {@link #IDLE_TIMEOUT_MS}.</p>
 *
 * <p>Ordering: after Spring Security (-100) and the maintenance hold (-50), so
 * only authenticated requests are checked.</p>
 */
@Component
@Order(-40)
public class IdleTimeoutFilter extends OncePerRequestFilter {

    /** Inactivity limit: 5 minutes. Keep in sync with app.js. */
    static final long IDLE_TIMEOUT_MS = 5 * 60 * 1000L;

    /** Session attribute that stores the epoch millis of the last user request. */
    static final String ACTIVITY_ATTRIBUTE = "LAST_USER_ACTIVITY_AT";

    private static final String LOGIN_TIMEOUT_URL = "/login.html?timeout=1";

    private static final Pattern STATIC_ASSET =
            Pattern.compile(".*\\.(css|js|svg|png|ico|jpg|jpeg|gif|woff2?|ttf|map)$");

    /** Automatic background polls - they must not keep an idle session alive. */
    private static final Set<String> PASSIVE_PATHS = Set.of(
            "/api/maintenance/status",
            "/api/vault/status",
            "/api/auth/csrf");

    private final VaultSession vaultSession;

    public IdleTimeoutFilter(VaultSession vaultSession) {
        this.vaultSession = vaultSession;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        HttpSession session = request.getSession(false);
        if (session == null || auth == null || !auth.isAuthenticated()
                || "anonymousUser".equals(auth.getPrincipal())) {
            chain.doFilter(request, response);
            return;
        }

        long now = System.currentTimeMillis();
        Object last = session.getAttribute(ACTIVITY_ATTRIBUTE);
        if (!(last instanceof Long lastActivity)) {
            session.setAttribute(ACTIVITY_ATTRIBUTE, now);
            chain.doFilter(request, response);
            return;
        }

        if (now - lastActivity > IDLE_TIMEOUT_MS) {
            timeout(request, response, session);
            return;
        }

        if (!isPassive(request)) {
            session.setAttribute(ACTIVITY_ATTRIBUTE, now);
        }
        chain.doFilter(request, response);
    }

    private void timeout(HttpServletRequest request, HttpServletResponse response,
                         HttpSession session) throws IOException {
        // Wipe this login's Credential Vault key before the session disappears.
        vaultSession.endSession(request);
        try {
            session.invalidate();
        } catch (IllegalStateException ignored) {
            // Session was already invalidated by another request.
        }
        SecurityContextHolder.clearContext();

        String uri = request.getRequestURI();
        boolean apiCall = uri.startsWith("/api/")
                || "XMLHttpRequest".equals(request.getHeader("X-Requested-With"));
        if (apiCall) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"status\":401,\"message\":\"Session expired due to inactivity\"}");
        } else {
            response.sendRedirect(request.getContextPath() + LOGIN_TIMEOUT_URL);
        }
    }

    private static boolean isPassive(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return PASSIVE_PATHS.contains(uri) || STATIC_ASSET.matcher(uri).matches();
    }
}
