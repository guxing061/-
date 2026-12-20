-- Repair inconsistent seed data and make the demo coupons usable from the
-- time this migration is applied.
--
-- Coupon 1 and 2 become currently valid for a year; coupon 3 stays expired so
-- the expired-coupon scenario remains demonstrable.
UPDATE coupon
SET start_time = DATE_SUB(NOW(), INTERVAL 30 DAY),
    end_time = DATE_ADD(NOW(), INTERVAL 365 DAY)
WHERE coupon_id IN (1, 2);

UPDATE coupon
SET start_time = DATE_SUB(NOW(), INTERVAL 60 DAY),
    end_time = DATE_SUB(NOW(), INTERVAL 1 DAY)
WHERE coupon_id = 3;

-- A coupon referenced by a paid/shipped/completed seeded order is used.
UPDATE user_coupon uc
JOIN orders o ON o.uc_id = uc.uc_id
SET uc.status = 1
WHERE o.status IN (2, 3, 4) AND uc.status = 0;

-- Unused coupons that are already past their expiry are marked expired.
UPDATE user_coupon uc
JOIN coupon c ON c.coupon_id = uc.coupon_id
SET uc.status = 2
WHERE uc.status = 0 AND c.end_time < NOW();

-- remain_count now means "remaining issuable quantity", consistent with
-- sp_claim_coupon. Recalculate it from the actual user_coupon rows.
UPDATE coupon c
LEFT JOIN (
    SELECT coupon_id, COUNT(*) AS claimed_count
    FROM user_coupon
    GROUP BY coupon_id
) claimed ON claimed.coupon_id = c.coupon_id
SET c.remain_count = GREATEST(c.total_count - COALESCE(claimed.claimed_count, 0), 0);

