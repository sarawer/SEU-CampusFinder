package me.sarawer.lost_and_found_campus_portal;

import lombok.RequiredArgsConstructor;
import me.sarawer.lost_and_found_campus_portal.entity.AppUser;
import me.sarawer.lost_and_found_campus_portal.repository.AppUserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private static final String LEGACY_ADMIN_EMAIL = "admin@seu.edu.bd";

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.bootstrap-admin.email:}")
    private String bootstrapAdminEmail;

    @Value("${app.bootstrap-admin.password:}")
    private String bootstrapAdminPassword;

    @Override
    public void run(String... args) {

        if (!StringUtils.hasText(bootstrapAdminEmail) || !StringUtils.hasText(bootstrapAdminPassword)) {
            disableLegacyAdmin();
            return;
        }

        if (bootstrapAdminPassword.length() < 12) {
            throw new IllegalStateException("APP_BOOTSTRAP_ADMIN_PASSWORD must contain at least 12 characters.");
        }

        AppUser existingAdmin = appUserRepository.findAppUsersByUsername(bootstrapAdminEmail.trim());
        if (existingAdmin != null && !"ADMIN".equals(existingAdmin.getRole())) {
            throw new IllegalStateException("APP_BOOTSTRAP_ADMIN_EMAIL already belongs to a non-admin account.");
        }

        if (existingAdmin == null) {
            AppUser admin = new AppUser();
            admin.setName("System Admin");
            admin.setUsername(bootstrapAdminEmail.trim());
            admin.setPassword(passwordEncoder.encode(bootstrapAdminPassword));
            admin.setRole("ADMIN");
            admin.setEnabled(true);
            appUserRepository.save(admin);
        } else if ("ADMIN".equals(existingAdmin.getRole())) {
            existingAdmin.setPassword(passwordEncoder.encode(bootstrapAdminPassword));
            existingAdmin.setEnabled(true);
            appUserRepository.save(existingAdmin);
        }

        if (!LEGACY_ADMIN_EMAIL.equalsIgnoreCase(bootstrapAdminEmail.trim())) {
            disableLegacyAdmin();
        }
    }

    private void disableLegacyAdmin() {
        AppUser legacyAdmin = appUserRepository.findAppUsersByUsername(LEGACY_ADMIN_EMAIL);
        if (legacyAdmin != null && "ADMIN".equals(legacyAdmin.getRole()) && legacyAdmin.isEnabled()) {
            legacyAdmin.setEnabled(false);
            appUserRepository.save(legacyAdmin);
        }
    }
}
