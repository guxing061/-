package com.shopping.auth;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Optional;

@Repository
public class UserRepository {

    private final JdbcClient jdbcClient;

    public UserRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Optional<UserAccount> findByUsername(String username) {
        return jdbcClient.sql("""
                        SELECT user_id, username, password, phone, role, reg_time
                        FROM `user`
                        WHERE username = :username
                        """)
                .param("username", username)
                .query(UserRepository::mapUser)
                .optional();
    }

    public Optional<UserAccount> findById(int userId) {
        return jdbcClient.sql("""
                        SELECT user_id, username, password, phone, role, reg_time
                        FROM `user`
                        WHERE user_id = :userId
                        """)
                .param("userId", userId)
                .query(UserRepository::mapUser)
                .optional();
    }

    public boolean existsByUsername(String username) {
        Integer count = jdbcClient.sql("SELECT COUNT(*) FROM `user` WHERE username = :username")
                .param("username", username)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }

    public int insert(String username, String passwordHash, String phone, int role) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO `user` (username, password, phone, role)
                        VALUES (:username, :password, :phone, :role)
                        """)
                .param("username", username)
                .param("password", passwordHash)
                .param("phone", phone, Types.VARCHAR)
                .param("role", role)
                .update(keyHolder);

        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Inserting a user did not return a generated key");
        }
        return key.intValue();
    }

    public int updatePassword(int userId, String passwordHash) {
        return jdbcClient.sql("UPDATE `user` SET password = :password WHERE user_id = :userId")
                .param("password", passwordHash)
                .param("userId", userId)
                .update();
    }

    public int updatePhone(int userId, String phone) {
        return jdbcClient.sql("UPDATE `user` SET phone = :phone WHERE user_id = :userId")
                .param("phone", phone, Types.VARCHAR)
                .param("userId", userId)
                .update();
    }

    private static UserAccount mapUser(ResultSet resultSet, int rowNumber) throws SQLException {
        return new UserAccount(
                resultSet.getInt("user_id"),
                resultSet.getString("username"),
                resultSet.getString("password"),
                resultSet.getString("phone"),
                resultSet.getInt("role"),
                resultSet.getTimestamp("reg_time").toLocalDateTime()
        );
    }
}
