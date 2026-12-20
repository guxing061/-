-- Coupon claim and expiry procedures.

DROP PROCEDURE IF EXISTS sp_claim_coupon;
DROP PROCEDURE IF EXISTS sp_expire_user_coupons;

DELIMITER //

CREATE PROCEDURE sp_claim_coupon(
    IN p_user_id INT,
    IN p_coupon_id INT,
    OUT p_uc_id INT,
    OUT p_msg VARCHAR(100)
)
proc: BEGIN
    DECLARE v_not_found TINYINT DEFAULT 0;
    DECLARE v_status TINYINT;
    DECLARE v_remain INT;
    DECLARE v_start DATETIME;
    DECLARE v_end DATETIME;
    DECLARE v_errno INT DEFAULT 0;
    DECLARE v_err VARCHAR(200);

    DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_not_found = 1;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_errno = MYSQL_ERRNO, v_err = MESSAGE_TEXT;
        ROLLBACK;
        SET p_uc_id = NULL;
        IF v_errno = 1062 THEN
            SET p_msg = '领取失败：您已领取过该优惠券';
        ELSEIF v_errno = 1452 THEN
            SET p_msg = '领取失败：用户或优惠券不存在';
        ELSE
            SET p_msg = LEFT(CONCAT('领取失败：数据库异常（', IFNULL(v_err, '未知错误'), '）'), 100);
        END IF;
    END;

    SET p_uc_id = NULL;
    SET p_msg = '领取失败';
    IF p_user_id IS NULL OR p_coupon_id IS NULL THEN
        SET p_msg = '领取失败：参数不正确';
        LEAVE proc;
    END IF;

    SET TRANSACTION ISOLATION LEVEL READ COMMITTED;
    START TRANSACTION;

    SET v_not_found = 0;
    SELECT status, remain_count, start_time, end_time
    INTO v_status, v_remain, v_start, v_end
    FROM coupon
    WHERE coupon_id = p_coupon_id
    FOR UPDATE;

    IF v_not_found = 1 OR v_status IS NULL THEN
        ROLLBACK;
        SET p_msg = '领取失败：优惠券不存在';
        LEAVE proc;
    END IF;
    IF v_status <> 1 THEN
        ROLLBACK;
        SET p_msg = '领取失败：优惠券已停止领取';
        LEAVE proc;
    END IF;
    IF NOW() < v_start THEN
        ROLLBACK;
        SET p_msg = '领取失败：优惠券尚未开始领取';
        LEAVE proc;
    END IF;
    IF NOW() > v_end THEN
        ROLLBACK;
        SET p_msg = '领取失败：优惠券已过期';
        LEAVE proc;
    END IF;
    IF v_remain <= 0 THEN
        ROLLBACK;
        SET p_msg = '领取失败：优惠券已领完';
        LEAVE proc;
    END IF;
    IF EXISTS (
        SELECT 1 FROM user_coupon
        WHERE user_id = p_user_id AND coupon_id = p_coupon_id
    ) THEN
        ROLLBACK;
        SET p_msg = '领取失败：您已领取过该优惠券';
        LEAVE proc;
    END IF;

    UPDATE coupon
    SET remain_count = remain_count - 1
    WHERE coupon_id = p_coupon_id
      AND status = 1
      AND remain_count > 0
      AND NOW() BETWEEN start_time AND end_time;
    IF ROW_COUNT() <> 1 THEN
        ROLLBACK;
        SET p_msg = '领取失败：优惠券已领完或已失效';
        LEAVE proc;
    END IF;

    INSERT INTO user_coupon (user_id, coupon_id, status)
    VALUES (p_user_id, p_coupon_id, 0);
    SET p_uc_id = LAST_INSERT_ID();

    COMMIT;
    SET p_msg = '领取成功';
END//

CREATE PROCEDURE sp_expire_user_coupons(OUT p_expired INT)
proc: BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        SET p_expired = 0;
    END;

    SET TRANSACTION ISOLATION LEVEL READ COMMITTED;
    START TRANSACTION;
    UPDATE user_coupon uc
    JOIN coupon c ON c.coupon_id = uc.coupon_id
    SET uc.status = 2
    WHERE uc.status = 0 AND c.end_time < NOW();
    SET p_expired = ROW_COUNT();
    COMMIT;
END//

DELIMITER ;

