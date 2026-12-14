package com.airtribe.taskmaster.user;

import com.airtribe.taskmaster.security.AuthUser;
import com.airtribe.taskmaster.user.UserDtos.LoginRequest;
import com.airtribe.taskmaster.user.UserDtos.RegisterRequest;
import com.airtribe.taskmaster.user.UserDtos.TokenResponse;
import com.airtribe.taskmaster.user.UserDtos.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth", description = "Registration, login and logout")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @SecurityRequirements
    @Operation(summary = "Create an account")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        UserResponse user = authService.register(request);
        return ResponseEntity.created(URI.create("/api/v1/users/me")).body(user);
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Exchange email + password for a JWT access token")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke the current access token")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal AuthUser me) {
        authService.logout(me);
        return ResponseEntity.noContent().build();
    }
}
