package com.artech.portfolio.auth.security;

import com.artech.portfolio.client.entity.Client;
import com.artech.portfolio.client.repository.ClientRepository;
import com.artech.portfolio.credential.service.VaultSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * On a successful login: clear the brute-force counters and honour the ?next=
 * deep link captured by the entry point (so "first page of the application"
 * still lands the user where they originally asked to go, defaulting to index).
 *
 * <p>CRED_V2: every login also starts a new vault session. The previous vault
 * token is dropped (its key wiped) and a fresh one is issued, so a logout / login
 * in the same browser - even when the browser keeps the same cookie session -
 * always asks for the Master Password again.</p>
 */
@Component
public class LoginSuccessHandler implements AuthenticationSuccessHandler {

    private final ClientRepository clientRepository;
    private final VaultSession vaultSession;

    public LoginSuccessHandler(ClientRepository clientRepository, VaultSession vaultSession) {
        this.clientRepository = clientRepository;
        this.vaultSession = vaultSession;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        // A new login never inherits an unlocked vault.
        vaultSession.startNewLogin(request);

        String pan = authentication.getName();
        List<Client> clients = clientRepository.findByPan(pan);
        if (!clients.isEmpty()) {
            Client client = clients.get(0);
            // BONDBP_V10 #4: block HOLD/CANCELLED
            String status = client.getStatus() == null ? com.artech.portfolio.client.util.ClientConstants.STATUS_ACTIVE : client.getStatus();
            if (com.artech.portfolio.client.util.ClientConstants.STATUS_HOLD.equals(status)) {
                org.springframework.security.core.context.SecurityContextHolder.clearContext();
                response.sendRedirect(request.getContextPath() + "/login.html?status=HOLD");
                return;
            }
            if (com.artech.portfolio.client.util.ClientConstants.STATUS_CANCELLED.equals(status)) {
                org.springframework.security.core.context.SecurityContextHolder.clearContext();
                response.sendRedirect(request.getContextPath() + "/login.html?status=CANCELLED");
                return;
            }
            if (client.getFailedAttempts() != 0 || client.getLockedUntil() != null) {
                client.setFailedAttempts(0);
                client.setLockedUntil(null);
                clientRepository.save(client);
            }
        }

        String next = request.getParameter("next");
        String target = "/index.html";
        if (next != null && !next.isBlank()) {
            String decoded = URLDecoder.decode(next, StandardCharsets.UTF_8);
            // Only allow same-site relative redirects (no open redirects).
            // Also reject backslashes and control characters: browsers treat
            // "/\\evil.com" like "//evil.com".
            boolean controlChar = decoded.chars().anyMatch(ch -> ch < 32 || ch == 127);
            if (decoded.startsWith("/") && !decoded.startsWith("//")
                    && decoded.indexOf('\\') < 0 && !controlChar) {
                target = decoded;
            }
        }
        response.sendRedirect(request.getContextPath() + target);
    }
}
