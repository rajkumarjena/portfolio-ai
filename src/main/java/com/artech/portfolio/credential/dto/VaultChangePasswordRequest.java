package com.artech.portfolio.credential.dto;

/**
 * CRED_V2 "Change Master Password": the current password proves the caller owns
 * this vault; the new one and its confirmation become the new root of trust.
 */
public record VaultChangePasswordRequest(String currentPassword, String newPassword,
                                         String confirmPassword) {
}
