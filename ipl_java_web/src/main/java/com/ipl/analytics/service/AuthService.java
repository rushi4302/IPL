package com.ipl.analytics.service;

import com.ipl.analytics.dto.auth.LoginRequest;
import com.ipl.analytics.dto.auth.SignupRequest;
import com.ipl.analytics.model.UserAccount;
import com.ipl.analytics.repository.UserAccountRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class AuthService {

    private final UserAccountRepository userAccountRepository;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthService(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Transactional
    public UserAccount register(SignupRequest request) {
        String username = normalize(request.getUsername());
        String email = normalize(request.getEmail()).toLowerCase();
        String password = request.getPassword() == null ? "" : request.getPassword().trim();

        if (username.length() < 3 || username.length() > 40) {
            throw new IllegalArgumentException("Username must be 3 to 40 characters.");
        }
        if (!isLikelyEmail(email)) {
            throw new IllegalArgumentException("Please provide a valid email address.");
        }
        if (password.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters.");
        }
        if (userAccountRepository.existsByUsernameIgnoreCase(username)) {
            throw new IllegalArgumentException("Username already exists.");
        }
        if (userAccountRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Email already exists.");
        }

        UserAccount user = new UserAccount();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        return userAccountRepository.save(user);
    }

    @Transactional(readOnly = true)
    public UserAccount authenticate(LoginRequest request) {
        String userInput = normalize(request.getUsername());
        String password = request.getPassword() == null ? "" : request.getPassword();
        if (userInput.isBlank() || password.isBlank()) {
            throw new IllegalArgumentException("Username/email and password are required.");
        }

        Optional<UserAccount> user = userInput.contains("@")
                ? userAccountRepository.findByEmailIgnoreCase(userInput.toLowerCase())
                : userAccountRepository.findByUsernameIgnoreCase(userInput);

        UserAccount existingUser = user.orElseThrow(() -> new IllegalArgumentException("Invalid username/email or password."));
        if (!passwordEncoder.matches(password, existingUser.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid username/email or password.");
        }
        return existingUser;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean isLikelyEmail(String email) {
        int atPos = email.indexOf('@');
        return atPos > 0 && atPos < email.length() - 1 && email.indexOf('.', atPos) > atPos + 1;
    }
}
