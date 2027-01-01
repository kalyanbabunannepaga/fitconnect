package com.fitconnect.profile;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The web side of signing up and logging in: reads requests, writes cookies, and leaves every decision to
 * the services. Attempts per address are limited by the gateway; per account by {@link LoginAttempts}.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /** Sign-up form. The code is needed only where the server can send email. */
    public record Register(@NotBlank @Size(max = 60) String name,
                           @NotBlank @Email @Size(max = 120) String email,
                           @Size(min = 8, max = 72) @NotBlank String password,
                           @Pattern(regexp = "\\d{6}") String code) {
    }

    /** Login form. The code is needed only once, for an address that was never confirmed. */
    public record Login(@NotBlank @Size(max = 120) String email, @NotBlank @Size(max = 72) String password,
                        @Pattern(regexp = "\\d{6}") String code) {
    }

    /** Asks for a code to be sent to this address. */
    public record CodeRequest(@NotBlank @Email @Size(max = 120) String email) {
    }

    /** Logs in with an emailed code. */
    public record CodeLogin(@NotBlank @Size(max = 120) String email,
                            @NotBlank @Pattern(regexp = "\\d{6}") String code) {
    }

    /** Sets a new password with an emailed code. */
    public record Reset(@NotBlank @Size(max = 120) String email,
                        @NotBlank @Pattern(regexp = "\\d{6}") String code,
                        @NotBlank @Size(min = 8, max = 72) String password) {
    }

    /** Which ways of logging in are switched on. */
    public record Options(boolean emailCode) {
    }

    private final EmailConfirmationService logins;
    private final LoginCodeService loginCodes;
    private final SignupCodeService signupCodes;
    private final SignupService signups;
    private final PasswordResetService resets;
    private final SessionService sessions;
    private final SessionCookie cookie;

    public AuthController(EmailConfirmationService logins, LoginCodeService loginCodes, SignupCodeService signupCodes,
                          SignupService signups, PasswordResetService resets, SessionService sessions,
                          SessionCookie cookie) {
        this.logins = logins;
        this.loginCodes = loginCodes;
        this.signupCodes = signupCodes;
        this.signups = signups;
        this.resets = resets;
        this.sessions = sessions;
        this.cookie = cookie;
    }

    /** Tells the login page which ways of logging in are switched on. */
    @GetMapping("/options")
    public Options options() {
        return new Options(loginCodes.available());
    }

    /** Sends a sign-up code. */
    @PostMapping("/register/code")
    public ResponseEntity<Void> sendSignupCode(@Valid @RequestBody CodeRequest request) {
        signupCodes.request(request.email());
        return ResponseEntity.accepted().build();
    }

    /** Creates an account and logs it in. */
    @PostMapping("/register")
    public ResponseEntity<SessionService.Session> register(@Valid @RequestBody Register request) {
        return loggedIn(sessions.open(
                signups.register(request.name(), request.email(), request.password(), request.code())));
    }

    /** Logs in with a password. Answers 202, without a session, when an emailed code is needed too. */
    @PostMapping("/login")
    public ResponseEntity<SessionService.Session> login(@Valid @RequestBody Login request) {
        return logins.login(request.email(), request.password(), request.code())
                .map(account -> loggedIn(sessions.open(account)))
                .orElseGet(() -> ResponseEntity.accepted().build());
    }

    /** Sends a login code. */
    @PostMapping("/code")
    public ResponseEntity<Void> sendCode(@Valid @RequestBody CodeRequest request) {
        loginCodes.request(request.email());
        return ResponseEntity.accepted().build();
    }

    /** Logs in with a code. */
    @PostMapping("/code/verify")
    public ResponseEntity<SessionService.Session> codeLogin(@Valid @RequestBody CodeLogin request) {
        return loggedIn(sessions.open(loginCodes.verify(request.email(), request.code())));
    }

    /** Sets a new password and logs in with it. */
    @PostMapping("/password/reset")
    public ResponseEntity<SessionService.Session> resetPassword(@Valid @RequestBody Reset request) {
        return loggedIn(sessions.open(resets.reset(request.email(), request.code(), request.password())));
    }

    /** Swaps the refresh cookie for a new access token. */
    @PostMapping("/refresh")
    public ResponseEntity<SessionService.Session> refresh(
            @CookieValue(name = SessionCookie.NAME, required = false) String token) {
        if (token == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Please log in again");
        }
        return loggedIn(sessions.renew(token));
    }

    /** Ends the login and removes the cookie. Safe to call when already logged out. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = SessionCookie.NAME, required = false) String token) {
        if (token != null) {
            sessions.close(token);
        }
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.removed()).build();
    }

    private ResponseEntity<SessionService.Session> loggedIn(SessionService.Opened opened) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.holding(opened.refreshToken()))
                .body(opened.session());
    }
}
