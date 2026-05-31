package org.learning.service;

import org.learning.model.UserRegistrationRequest;
import org.learning.model.UserResponse;
import org.learning.util.DataSourceUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

public class UserServiceImpl implements UserService {

    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Override
    public UserResponse getUser(UUID userId) {
        String sql = """
                SELECT id, user_name, first_name, last_name, age, gender
                FROM "user"
                WHERE id = ?
                """;

        try (Connection conn = DataSourceUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, userId);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapToUserResponse(rs);
                }
            }
        } catch (SQLException e) {
            log.error("Failed to fetch user with userId={}", userId, e);
            throw new RuntimeException("Failed to fetch user", e);
        }
        return null;
    }

    @Override
    public UserResponse registerUser(UserRegistrationRequest registrationRequest) {
        String sql = """
                INSERT INTO "user" (id, user_name, password, first_name, last_name, age, gender)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;

        UUID id = UUID.randomUUID();
        try (Connection conn = DataSourceUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, id);
            ps.setString(2, registrationRequest.getUserName());
            ps.setString(3, passwordEncoder.encode(registrationRequest.getPassword()));
            ps.setString(4, registrationRequest.getFirstName());
            ps.setString(5, registrationRequest.getLastName());
            ps.setShort(6, registrationRequest.getAge());
            ps.setString(7, registrationRequest.getGender().name());
            ps.executeUpdate();
        } catch (SQLException e) {
            log.error("Failed to register user with userName={}", registrationRequest.getUserName(), e);
            throw new RuntimeException("Failed to register user", e);
        }

        return new UserResponse(id, registrationRequest.getUserName(),
                registrationRequest.getFirstName(), registrationRequest.getLastName(),
                registrationRequest.getAge(), registrationRequest.getGender().name());
    }

    @Override
    public UserResponse validateLogin(String userName, String password) {
        String sql = """
                SELECT id, user_name, password, first_name, last_name, age, gender
                FROM "user"
                WHERE user_name = ?
                """;

        try (Connection conn = DataSourceUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, userName);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String storedHash = rs.getString("password");
                    if (!passwordEncoder.matches(password, storedHash)) {
                        return null;
                    }
                    return mapToUserResponse(rs);
                }
            }
        } catch (SQLException e) {
            log.error("Failed to validate login for userName={}", userName, e);
            throw new RuntimeException("Failed to validate login", e);
        }
        return null;
    }

    private UserResponse mapToUserResponse(ResultSet rs) throws SQLException {
        return new UserResponse(
                rs.getObject("id", UUID.class),
                rs.getString("user_name"),
                rs.getString("first_name"),
                rs.getString("last_name"),
                rs.getShort("age"),
                rs.getString("gender")
        );
    }
}
