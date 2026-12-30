package com.artech.portfolio.credential.dto;

/**
 * CRED_V1 "Add Credential" / "Edit Credential". On an edit {@code password} may be
 * left blank to keep the stored one - the screen never sends a password it did
 * not just encrypt itself.
 */
public record CredentialRequest(String appName, String username,
                                String password, String website, String notes) {
}
