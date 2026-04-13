package com.ipl.analytics.controller;

import com.ipl.analytics.config.ApiAuthInterceptor;
import com.ipl.analytics.dto.auth.LoginRequest;
import com.ipl.analytics.dto.auth.SignupRequest;
import com.ipl.analytics.model.UserAccount;
import com.ipl.analytics.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/signup")
    public ResponseEntity<Map<String, Object>> signup(@RequestBody SignupRequest request, HttpServletRequest servletRequest) {
        UserAccount user = authService.register(request);
        setSession(servletRequest, user);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "authenticated", true,
                "username", user.getUsername(),
                "email", user.getEmail(),
                "message", "Account created successfully."
        ));
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        UserAccount user = authService.authenticate(request);
        setSession(servletRequest, user);
        return Map.of(
                "authenticated", true,
                "username", user.getUsername(),
                "email", user.getEmail(),
                "message", "Login successful."
        );
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return Map.of("authenticated", false, "message", "Logged out.");
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || session.getAttribute(ApiAuthInterceptor.SESSION_USER_ID) == null) {
            return Map.of("authenticated", false);
        }
        return Map.of(
                "authenticated", true,
                "userId", session.getAttribute(ApiAuthInterceptor.SESSION_USER_ID),
                "username", session.getAttribute(ApiAuthInterceptor.SESSION_USERNAME)
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    private void setSession(HttpServletRequest request, UserAccount user) {
        HttpSession session = request.getSession(true);
        session.setAttribute(ApiAuthInterceptor.SESSION_USER_ID, user.getId());
        session.setAttribute(ApiAuthInterceptor.SESSION_USERNAME, user.getUsername());
    }
}
