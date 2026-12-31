package com.fitconnect.profile;

import org.springframework.stereotype.Service;

/** Creates an account, after the email address has been proved wherever this server can send email. */
@Service
public class SignupService {

    private final SignupCodeService codes;
    private final AccountService accounts;

    public SignupService(SignupCodeService codes, AccountService accounts) {
        this.codes = codes;
        this.accounts = accounts;
    }

    /**
     * Signs up a new member.
     *
     * @param code the code sent to the address, or null when this server sends none
     * @throws ApiException if the code is wrong or the address already has an account
     */
    public AccountService.Account register(String name, String email, String password, String code) {
        if (codes.required()) {
            codes.verify(email, code);
        }
        return accounts.register(name, email, password);
    }
}
