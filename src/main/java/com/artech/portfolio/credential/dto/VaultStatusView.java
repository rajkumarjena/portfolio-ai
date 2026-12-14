package com.artech.portfolio.credential.dto;

/**
 * CRED_V2 - what the screen needs to decide which panel to show: whether this
 * user has a vault at all and whether its key is currently in memory. Never
 * carries a key, a password or the salt.
 *
 * <p>{@code sessionMinutes} is the hard limit: after that many minutes from the
 * last Master Password verification the vault locks itself.</p>
 */
public record VaultStatusView(boolean initialized, boolean unlocked, int sessionMinutes) {
}
