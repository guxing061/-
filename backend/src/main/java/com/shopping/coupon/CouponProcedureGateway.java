package com.shopping.coupon;

import com.shopping.coupon.CouponDtos.ClaimResult;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.CallableStatement;
import java.sql.Types;

@Repository
public class CouponProcedureGateway {

    private final JdbcTemplate jdbcTemplate;

    public CouponProcedureGateway(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public ClaimResult claim(int userId, int couponId) {
        ClaimResult result = jdbcTemplate.execute((ConnectionCallback<ClaimResult>) connection -> {
            try (CallableStatement statement = connection.prepareCall("{call sp_claim_coupon(?, ?, ?, ?)}")) {
                statement.setInt(1, userId);
                statement.setInt(2, couponId);
                statement.registerOutParameter(3, Types.INTEGER);
                statement.registerOutParameter(4, Types.VARCHAR);
                statement.execute();
                int ucId = statement.getInt(3);
                return new ClaimResult(
                        statement.wasNull() ? null : ucId,
                        statement.getString(4)
                );
            }
        });
        if (result == null) {
            throw new IllegalStateException("sp_claim_coupon returned no result");
        }
        return result;
    }

    public int expireUserCoupons() {
        Integer expired = jdbcTemplate.execute((ConnectionCallback<Integer>) connection -> {
            try (CallableStatement statement = connection.prepareCall("{call sp_expire_user_coupons(?)}")) {
                statement.registerOutParameter(1, Types.INTEGER);
                statement.execute();
                return statement.getInt(1);
            }
        });
        return expired == null ? 0 : expired;
    }
}

