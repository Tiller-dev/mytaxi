package com.mytaxi.service;

import com.mytaxi.domain.AppUser;
import com.mytaxi.domain.Driver;
import com.mytaxi.domain.Owner;
import com.mytaxi.domain.Passenger;
import com.mytaxi.domain.Role;
import com.mytaxi.dto.AuthDtos.AuthResponse;
import com.mytaxi.dto.AuthDtos.LoginRequest;
import com.mytaxi.dto.AuthDtos.RegisterRequest;
import com.mytaxi.repo.AppUserRepository;
import com.mytaxi.repo.DriverRepository;
import com.mytaxi.repo.OwnerRepository;
import com.mytaxi.repo.PassengerRepository;
import com.mytaxi.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Locale;

@Service
public class AuthService {

    private final AppUserRepository users;
    private final DriverRepository drivers;
    private final PassengerRepository passengers;
    private final OwnerRepository owners;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(AppUserRepository users, DriverRepository drivers, PassengerRepository passengers,
                       OwnerRepository owners, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.drivers = drivers;
        this.passengers = passengers;
        this.owners = owners;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Transactional
    public AuthResponse login(LoginRequest req) {
        AppUser user = users.findByUsername(req.username().trim())
                .orElseThrow(() -> new BusinessException("Wrong username or password", HttpStatus.UNAUTHORIZED));
        if (!encoder.matches(req.password(), user.getPasswordHash())) {
            throw new BusinessException("Wrong username or password", HttpStatus.UNAUTHORIZED);
        }
        String token = jwt.issue(user.getUsername(), user.getRole().name(), user.getId());
        return new AuthResponse(token, user.getId(), user.getUsername(), user.getFullName(), user.getRole().name());
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        Role role;
        try {
            role = Role.valueOf(req.role().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException("role must be DRIVER, PASSENGER or OWNER", HttpStatus.BAD_REQUEST);
        }
        if (users.existsByUsername(req.username())) {
            throw new BusinessException("Username already taken", HttpStatus.BAD_REQUEST);
        }
        if (users.existsByEmail(req.email())) {
            throw new BusinessException("Email already registered", HttpStatus.BAD_REQUEST);
        }
        AppUser user = new AppUser();
        user.setUsername(req.username().trim());
        user.setEmail(req.email().trim());
        user.setFullName(req.fullName().trim());
        user.setPhone(req.phone().trim());
        user.setPasswordHash(encoder.encode(req.password()));
        user.setRole(role);
        users.save(user);

        switch (role) {
            case PASSENGER -> {
                Passenger p = new Passenger();
                p.setUser(user);
                p.setWalletBalance(new BigDecimal("50.00"));
                passengers.save(p);
            }
            case DRIVER -> {
                Driver d = new Driver();
                d.setUser(user);
                drivers.save(d);
            }
            case OWNER -> {
                Owner o = new Owner();
                o.setUser(user);
                owners.save(o);
            }
        }
        String token = jwt.issue(user.getUsername(), user.getRole().name(), user.getId());
        return new AuthResponse(token, user.getId(), user.getUsername(), user.getFullName(), user.getRole().name());
    }
}
