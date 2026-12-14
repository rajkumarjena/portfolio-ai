package com.artech.portfolio.auth.security;

import com.artech.portfolio.credential.service.VaultSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.stereotype.Component;

/**
 * CRED_V2: a logout wipes the Credential Vault key of that session.
 *
 * <p>Without this the unwrapped key would stay in memory until its five minute
 * window ended, and - when the browser reuses the same session - the next user of
 * that browser could find the vault already open. The Master Password itself is
 * never stored anywhere, so there is nothing else to clear.</p>
 */
@Component
public class VaultLogoutHandler implements LogoutHandler {

    private final VaultSession vaultSession;

    public VaultLogoutHandler(VaultSession vaultSession) {
        this.vaultSession = vaultSession;
    }

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response,
                       Authentication authentication) {
        vaultSession.endSession(request);
    }
}
