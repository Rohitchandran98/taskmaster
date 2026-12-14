package com.airtribe.taskmaster.user;

import com.airtribe.taskmaster.common.ConflictException;
import com.airtribe.taskmaster.common.UnauthorizedException;
import com.airtribe.taskmaster.security.AuthUser;
import com.airtribe.taskmaster.security.JwtService;
import com.airtribe.taskmaster.security.TokenDenylistService;
import com.airtribe.taskmaster.user.UserDtos.LoginRequest;
import com.airtribe.taskmaster.user.UserDtos.RegisterRequest;
import com.airtribe.taskmaster.user.UserDtos.TokenResponse;
import com.airtribe.taskmaster.user.UserDtos.UserResponse;
import java.util.Locale;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenDenylistService denylist;
    // dummy hash so login takes the same time when the email doesn't exist
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService,
                       TokenDenylistService denylist) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.denylist = denylist;
        this.dummyHash = passwordEncoder.encode("timing-equaliser-not-a-real-password");
    }

    public static String normaliseEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public UserResponse register(RegisterRequest req) {
        String email = normaliseEmail(req.email());
        if (users.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists");
        }
        User user = users.save(new User(email, passwordEncoder.encode(req.password()), req.fullName().trim()));
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest req) {
        Optional<User> user = users.findByEmail(normaliseEmail(req.email()));
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(req.password(), hash);
        if (user.isEmpty() || !matches) {
            throw new UnauthorizedException("Invalid email or password");
        }
        User u = user.get();
        JwtService.IssuedToken token = jwtService.issue(u.getId(), u.getEmail());
        return new TokenResponse(token.token(), "Bearer", token.expiresAt(), UserResponse.from(u));
    }

    public void logout(AuthUser current) {
        denylist.revoke(current);
    }
}
