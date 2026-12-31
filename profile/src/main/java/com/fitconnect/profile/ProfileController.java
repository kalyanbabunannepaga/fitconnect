package com.fitconnect.profile;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A member's own details. The account comes from the token, never from the request. */
@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    /** A new display name. */
    public record Rename(@NotBlank @Size(max = 60) String name) {
    }

    /** A picture as a data URL, or null for none. */
    public record Photo(String photo) {
    }

    private final AccountService accounts;
    private final PhotoService photos;

    public ProfileController(AccountService accounts, PhotoService photos) {
        this.accounts = accounts;
        this.photos = photos;
    }

    /** The logged-in person's account. */
    @GetMapping
    public AccountService.Account mine(@AuthenticationPrincipal Jwt jwt) {
        return accounts.get(Long.parseLong(jwt.getSubject()));
    }

    /** Changes the display name. */
    @PutMapping
    public AccountService.Account rename(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Rename body) {
        return accounts.rename(Long.parseLong(jwt.getSubject()), body.name());
    }

    /** The logged-in person's picture. */
    @GetMapping("/photo")
    public Photo photo(@AuthenticationPrincipal Jwt jwt) {
        return new Photo(photos.find(Long.parseLong(jwt.getSubject())));
    }

    /** Saves or removes the picture. */
    @PutMapping("/photo")
    public Photo setPhoto(@AuthenticationPrincipal Jwt jwt, @RequestBody Photo body) {
        photos.save(Long.parseLong(jwt.getSubject()), body.photo());
        return body;
    }
}
