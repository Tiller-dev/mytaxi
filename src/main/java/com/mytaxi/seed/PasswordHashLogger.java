package com.mytaxi.seed;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Prints the BCrypt hash of the demo password once at start-up so the seed migration can be
 * verified (and copied, should the demo password ever change). No-op work, dev convenience only.
 */
@Component
public class PasswordHashLogger implements ApplicationRunner {

    private final PasswordEncoder encoder;

    public PasswordHashLogger(PasswordEncoder encoder) {
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (Boolean.getBoolean("mytaxi.printDemoHash")) {
            System.out.println("DEMO_HASH(mytaxi123)=" + encoder.encode("mytaxi123"));
        }
    }
}
