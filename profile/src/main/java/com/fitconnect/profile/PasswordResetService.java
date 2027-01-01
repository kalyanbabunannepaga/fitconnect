package com.fitconnect.profile;

import org.springframework.stereotype.Service;

/** Forgot password: an emailed code proves the address, then every older login is ended. */
@Service
public class PasswordResetService {

    private final LoginCodeService codes;
    private final AccountService accounts;
    private final TokenService tokens;
    private final EmailConfirmationService confirmations;

    public PasswordResetService(LoginCodeService codes, AccountService accounts, TokenService tokens,
                                EmailConfirmationService confirmations) {
        this.codes = codes;
        this.accounts = accounts;
        this.tokens = tokens;
        this.confirmations = confirmations;
    }

    /**
     * Sets a new password and logs the account out everywhere.
     *
     * @throws ApiException if the code is wrong or the account is blocked
     */
    public AccountService.Account reset(String email, String code, String newPassword) {
        AccountService.Account account = codes.verify(email, code);
        accounts.requireAllowed(account.id());
        accounts.setPassword(account.id(), newPassword);
        tokens.revokeAll(account.id());
        confirmations.confirm(account.id());
        return account;
    }
}
