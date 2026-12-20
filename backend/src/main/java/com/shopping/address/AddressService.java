package com.shopping.address;

import com.shopping.address.AddressDtos.AddressRequest;
import com.shopping.address.AddressDtos.AddressResponse;
import com.shopping.common.exception.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Service
public class AddressService {

    private final JdbcClient jdbcClient;

    public AddressService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<AddressResponse> list(int userId) {
        return jdbcClient.sql("""
                        SELECT addr_id, receiver, phone, detail, is_default
                        FROM address
                        WHERE user_id = :userId
                        ORDER BY is_default DESC, addr_id ASC
                        """)
                .param("userId", userId)
                .query(AddressService::mapAddress)
                .list();
    }

    public Optional<AddressResponse> findOwned(int userId, int addressId) {
        return findOwnedRecord(userId, addressId).map(AddressService::toResponse);
    }

    @Transactional
    public AddressResponse create(int userId, AddressRequest request) {
        int existing = countForUser(userId);
        boolean makeDefault = request.isDefault() || existing == 0;
        if (makeDefault) {
            clearDefault(userId);
        }

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO address (user_id, receiver, phone, detail, is_default)
                        VALUES (:userId, :receiver, :phone, :detail, :isDefault)
                        """)
                .param("userId", userId)
                .param("receiver", request.receiver().trim())
                .param("phone", request.phone().trim())
                .param("detail", request.detail().trim())
                .param("isDefault", makeDefault)
                .update(keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Creating an address did not return a generated key");
        }
        return findOwnedRecord(userId, key.intValue())
                .map(AddressService::toResponse)
                .orElseThrow(() -> ApiException.internal("创建地址后无法读取"));
    }

    @Transactional
    public AddressResponse update(int userId, int addressId, AddressRequest request) {
        AddressRecord current = findOwnedRecord(userId, addressId)
                .orElseThrow(() -> ApiException.notFound("收货地址不存在"));

        if (request.isDefault()) {
            clearDefault(userId);
        }
        jdbcClient.sql("""
                        UPDATE address
                        SET receiver = :receiver,
                            phone = :phone,
                            detail = :detail,
                            is_default = :isDefault
                        WHERE addr_id = :addressId AND user_id = :userId
                        """)
                .param("receiver", request.receiver().trim())
                .param("phone", request.phone().trim())
                .param("detail", request.detail().trim())
                .param("isDefault", request.isDefault())
                .param("addressId", addressId)
                .param("userId", userId)
                .update();

        if (!request.isDefault()) {
            ensureDefault(userId);
        }
        return findOwnedRecord(userId, current.addrId())
                .map(AddressService::toResponse)
                .orElseThrow(() -> ApiException.notFound("收货地址不存在"));
    }

    @Transactional
    public AddressResponse setDefault(int userId, int addressId) {
        findOwnedRecord(userId, addressId)
                .orElseThrow(() -> ApiException.notFound("收货地址不存在"));
        clearDefault(userId);
        jdbcClient.sql("UPDATE address SET is_default = 1 WHERE addr_id = :addressId AND user_id = :userId")
                .param("addressId", addressId)
                .param("userId", userId)
                .update();
        return findOwnedRecord(userId, addressId)
                .map(AddressService::toResponse)
                .orElseThrow(() -> ApiException.notFound("收货地址不存在"));
    }

    @Transactional
    public void delete(int userId, int addressId) {
        AddressRecord current = findOwnedRecord(userId, addressId)
                .orElseThrow(() -> ApiException.notFound("收货地址不存在"));
        jdbcClient.sql("DELETE FROM address WHERE addr_id = :addressId AND user_id = :userId")
                .param("addressId", addressId)
                .param("userId", userId)
                .update();
        if (current.isDefault()) {
            ensureDefault(userId);
        }
    }

    private Optional<AddressRecord> findOwnedRecord(int userId, int addressId) {
        return jdbcClient.sql("""
                        SELECT addr_id, receiver, phone, detail, is_default
                        FROM address
                        WHERE addr_id = :addressId AND user_id = :userId
                        """)
                .param("addressId", addressId)
                .param("userId", userId)
                .query((rs, rowNum) -> new AddressRecord(
                        rs.getInt("addr_id"),
                        rs.getString("receiver"),
                        rs.getString("phone"),
                        rs.getString("detail"),
                        rs.getBoolean("is_default")
                ))
                .optional();
    }

    private int countForUser(int userId) {
        Integer count = jdbcClient.sql("SELECT COUNT(*) FROM address WHERE user_id = :userId")
                .param("userId", userId)
                .query(Integer.class)
                .single();
        return count == null ? 0 : count;
    }

    private void clearDefault(int userId) {
        jdbcClient.sql("UPDATE address SET is_default = 0 WHERE user_id = :userId")
                .param("userId", userId)
                .update();
    }

    private void ensureDefault(int userId) {
        Integer defaultCount = jdbcClient.sql("""
                        SELECT COUNT(*) FROM address
                        WHERE user_id = :userId AND is_default = 1
                        """)
                .param("userId", userId)
                .query(Integer.class)
                .single();
        if (defaultCount != null && defaultCount > 0) {
            return;
        }
        Integer firstId = jdbcClient.sql("SELECT MIN(addr_id) FROM address WHERE user_id = :userId")
                .param("userId", userId)
                .query(Integer.class)
                .single();
        if (firstId != null) {
            jdbcClient.sql("UPDATE address SET is_default = 1 WHERE addr_id = :addrId AND user_id = :userId")
                    .param("addrId", firstId)
                    .param("userId", userId)
                    .update();
        }
    }

    private static AddressResponse mapAddress(ResultSet resultSet, int rowNumber) throws SQLException {
        return new AddressResponse(
                resultSet.getInt("addr_id"),
                resultSet.getString("receiver"),
                resultSet.getString("phone"),
                resultSet.getString("detail"),
                resultSet.getBoolean("is_default")
        );
    }

    private static AddressResponse toResponse(AddressRecord record) {
        return new AddressResponse(record.addrId(), record.receiver(), record.phone(), record.detail(), record.isDefault());
    }

    private record AddressRecord(int addrId, String receiver, String phone, String detail, boolean isDefault) {
    }
}

