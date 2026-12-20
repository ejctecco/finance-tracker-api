package com.ejctecco.finance.auth;

import com.ejctecco.finance.auth.dto.LoginRequest;
import com.ejctecco.finance.auth.dto.LoginResponse;
import com.ejctecco.finance.auth.dto.RegisterRequest;
import com.ejctecco.finance.auth.dto.RegisterResponse;
import com.ejctecco.finance.auth.events.UserRegisteredEvent;
import com.ejctecco.finance.common.error.ConflictException;
import com.ejctecco.finance.common.error.UnauthorizedException;
import com.ejctecco.finance.user.User;
import com.ejctecco.finance.user.UserRepository;
import java.util.Locale;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    static final String INVALID_CREDENTIALS = "Invalid credentials";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final ApplicationEventPublisher events;
    /** Hash checked when the email does not exist, so both failure paths cost the same. */
    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService, ApplicationEventPublisher events) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.events = events;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email already registered");
        }
        User user;
        try {
            user = userRepository.saveAndFlush(new User(email, passwordEncoder.encode(request.password())));
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Email already registered");
        }
        events.publishEvent(new UserRegisteredEvent(user.getId()));
        return new RegisterResponse(user.getId(), user.getEmail());
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(normalize(request.email())).orElse(null);
        String hash = user != null ? user.getPasswordHash() : dummyHash;
        boolean matches = passwordEncoder.matches(request.password(), hash);
        if (user == null || !matches) {
            throw new UnauthorizedException(INVALID_CREDENTIALS);
        }
        return LoginResponse.bearer(jwtService.generateToken(user.getId(), user.getEmail()),
                jwtService.expiresInSeconds());
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
