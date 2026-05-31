package org.learning.service;

import org.learning.model.UserRegistrationRequest;
import org.learning.model.UserResponse;

import java.util.UUID;

public interface UserService {

    UserResponse getUser(UUID userId);

    UserResponse registerUser(UserRegistrationRequest registrationRequest);

    UserResponse validateLogin(String userName, String password);
}
