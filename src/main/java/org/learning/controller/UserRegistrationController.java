package org.learning.controller;

import org.learning.model.LoginRequest;
import org.learning.model.UserRegistrationRequest;
import org.learning.model.UserResponse;
import org.learning.service.UserService;
import org.learning.service.UserServiceImpl;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/user")
public class UserRegistrationController {

    private final UserService userService = new UserServiceImpl();

    @GetMapping("")
    public UserResponse getUser(@RequestParam UUID userId) {
        return userService.getUser(userId);
    }

    @PostMapping("/validate")
    public UserResponse validateLogin(@RequestBody LoginRequest request) {
        return userService.validateLogin(request.getUserName(), request.getPassword());
    }

    @PostMapping("/register")
    public UserResponse registerUser(@RequestBody UserRegistrationRequest request) {
        return userService.registerUser(request);
    }
}
