package com.airtribe.taskmaster.user;

import com.airtribe.taskmaster.security.AuthUser;
import com.airtribe.taskmaster.user.UserDtos.ChangePasswordRequest;
import com.airtribe.taskmaster.user.UserDtos.UpdateProfileRequest;
import com.airtribe.taskmaster.user.UserDtos.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/me")
@Tag(name = "Profile", description = "The authenticated user's own profile")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "Get my profile")
    public UserResponse me(@AuthenticationPrincipal AuthUser me) {
        return userService.me(me.id());
    }

    @PatchMapping
    @Operation(summary = "Update my profile (only the fields sent are changed)")
    public UserResponse update(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody UpdateProfileRequest request) {
        return userService.update(me.id(), request);
    }

    @PutMapping("/password")
    @Operation(summary = "Change my password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal AuthUser me,
                                               @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(me.id(), request);
        return ResponseEntity.noContent().build();
    }
}
