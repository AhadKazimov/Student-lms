package com.educationalproject.studentlms.config;

import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;

    public AdminSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       @Value("${app.admin.password}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        String adminEmail = "admin@university.edu";

        var existing = userRepository.findByEmail(adminEmail);
        if (existing.isPresent()) {
            // Still on the starting password from the settings file: it must be changed at the next login.
            User admin = existing.get();
            if (!admin.isMustChangePassword() && passwordEncoder.matches(adminPassword, admin.getPasswordHash())) {
                admin.setMustChangePassword(true);
                userRepository.save(admin);
                System.out.println("Admin account still has its starting password: it must be changed at the next login.");
            }
            return;
        }

        User admin = new User();
        admin.setFirstName("System");
        admin.setLastName("Admin");
        admin.setEmail(adminEmail);
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setRole(User.Role.ADMIN);
        admin.setMustChangePassword(true); // the starting password is in a settings file: change it at first login
        userRepository.save(admin);

        System.out.println("Admin account created: " + adminEmail);
    }
}