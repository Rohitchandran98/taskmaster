package com.airtribe.taskmaster.user;

import com.airtribe.taskmaster.common.BadRequestException;
import com.airtribe.taskmaster.common.UnauthorizedException;
import com.airtribe.taskmaster.user.UserDtos.ChangePasswordRequest;
import com.airtribe.taskmaster.user.UserDtos.UpdateProfileRequest;
import com.airtribe.taskmaster.user.UserDtos.UserResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    // a token for a deleted account is treated as 401
    @Transactional(readOnly = true)
    public User require(Long userId) {
        return users.findById(userId).orElseThrow(() -> new UnauthorizedException("Account no longer exists"));
    }

    @Transactional(readOnly = true)
    public UserResponse me(Long userId) {
        return UserResponse.from(require(userId));
    }

    @Transactional
    public UserResponse update(Long userId, UpdateProfileRequest req) {
        User user = require(userId);
        if (req.fullName() != null) {
            user.setFullName(req.fullName().trim());
        }
        if (req.bio() != null) {
            user.setBio(req.bio().isBlank() ? null : req.bio().trim());
        }
        return UserResponse.from(user);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest req) {
        User user = require(userId);
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
    }
}
