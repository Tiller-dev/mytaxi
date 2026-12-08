package com.mytaxi.service;

import com.mytaxi.domain.AppUser;
import com.mytaxi.repo.AppUserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Resolves the authenticated principal into our own user rows. */
@Component
public class CurrentUser {

    private final AppUserRepository users;

    public CurrentUser(AppUserRepository users) {
        this.users = users;
    }

    public AppUser user() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new BusinessException("Not signed in", org.springframework.http.HttpStatus.UNAUTHORIZED);
        }
        return users.findByUsername(auth.getName())
                .orElseThrow(() -> new NotFoundException("User " + auth.getName() + " not found"));
    }

    public Long userId() {
        return user().getId();
    }
}
