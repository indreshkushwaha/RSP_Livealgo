package com.recurrentsolution.trading.bootstrap;

import com.recurrentsolution.trading.application.port.PasswordHasherPort;
import com.recurrentsolution.trading.application.port.UserRepository;
import com.recurrentsolution.trading.domain.user.AppUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates a demo user on startup if it does not already exist.
 *
 * <p>Credentials are shown on the login page for local development and demos.</p>
 */
@Component
public class DemoUserBootstrapService implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger log = LoggerFactory.getLogger(DemoUserBootstrapService.class);

    public static final String DEMO_EMAIL = "demo@livealgo.com";
    public static final String DEMO_PASSWORD = "demo123456";
    public static final String DEMO_DISPLAY_NAME = "Demo User";

    private final UserRepository userRepository;
    private final PasswordHasherPort passwordHasher;

    public DemoUserBootstrapService(UserRepository userRepository, PasswordHasherPort passwordHasher) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
    }

    @Override
    @Transactional
    public void onApplicationEvent(ApplicationReadyEvent event) {
        if (userRepository.existsByEmail(DEMO_EMAIL)) {
            log.debug("DemoUserBootstrapService: demo user already exists");
            return;
        }

        AppUser demoUser = AppUser.create(
            DEMO_EMAIL,
            passwordHasher.hash(DEMO_PASSWORD),
            DEMO_DISPLAY_NAME
        );
        userRepository.save(demoUser);

        log.info("DemoUserBootstrapService: created demo user email={} userId={}",
                DEMO_EMAIL, demoUser.userId());
    }
}
