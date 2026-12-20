package com.shopping.order;

import com.shopping.coupon.CouponService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class MaintenanceScheduler {

    private static final Logger log = LoggerFactory.getLogger(MaintenanceScheduler.class);

    private final OrderService orderService;
    private final CouponService couponService;

    public MaintenanceScheduler(OrderService orderService, CouponService couponService) {
        this.orderService = orderService;
        this.couponService = couponService;
    }

    @Scheduled(
            fixedDelayString = "${app.maintenance.scan-ms:60000}",
            initialDelayString = "${app.maintenance.initial-delay-ms:45000}"
    )
    public void runMaintenance() {
        try {
            int expiredOrders = orderService.expireTimedOutOrders();
            int expiredCoupons = couponService.expireUserCoupons();
            if (expiredOrders > 0 || expiredCoupons > 0) {
                log.info("Maintenance closed {} orders and expired {} user coupons",
                        expiredOrders, expiredCoupons);
            }
        } catch (RuntimeException exception) {
            log.error("Scheduled maintenance failed", exception);
        }
    }
}
