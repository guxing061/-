package com.shopping.report;

import com.shopping.common.api.ApiResponse;
import com.shopping.report.ReportDtos.RepurchaseReport;
import com.shopping.report.ReportDtos.SalesPoint;
import com.shopping.report.ReportDtos.TopProduct;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/admin/reports")
@Tag(name = "统计报表", description = "热销商品、复购率和销售趋势")
@SecurityRequirement(name = "bearerAuth")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/top-products")
    @Operation(summary = "热销商品 Top N", description = "按销售件数降序，统计已支付/已发货/已完成订单。")
    public ApiResponse<List<TopProduct>> topProducts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false, defaultValue = "10") Integer limit
    ) {
        return ApiResponse.ok("获取成功", reportService.topProducts(startDate, endDate, limit));
    }

    @GetMapping("/repurchase")
    @Operation(summary = "用户复购率", description = "所选日期范围内有效订单数不少于 2 的买家占比。")
    public ApiResponse<RepurchaseReport> repurchase(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        return ApiResponse.ok("获取成功", reportService.repurchase(startDate, endDate));
    }

    @GetMapping("/sales")
    @Operation(summary = "销售额趋势", description = "按支付日期或月份聚合，返回每期销售额和累计销售额。")
    public ApiResponse<List<SalesPoint>> sales(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false, defaultValue = "day") String granularity
    ) {
        return ApiResponse.ok("获取成功", reportService.sales(startDate, endDate, granularity));
    }
}

