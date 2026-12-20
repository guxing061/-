package com.shopping.admin;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class AdminContentDtos {

    private AdminContentDtos() {
    }

    public record AdminReviewView(
            int reviewId,
            String orderNo,
            String username,
            String productName,
            String skuSpec,
            int rating,
            String content,
            LocalDateTime createTime
    ) {
    }

    public record StockLogView(
            int logId,
            int skuId,
            String productName,
            String spec,
            int changeCount,
            int changeType,
            Integer orderId,
            String orderNo,
            LocalDateTime createTime
    ) {
    }
}

