package com.shopping.admin;

import com.shopping.admin.AdminContentDtos.AdminReviewView;
import com.shopping.admin.AdminContentDtos.StockLogView;
import com.shopping.common.api.ApiResponse;
import com.shopping.common.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "后台内容与库存流水", description = "评价查看和库存流水查看")
@SecurityRequirement(name = "bearerAuth")
public class AdminContentController {

    private final AdminContentService adminContentService;

    public AdminContentController(AdminContentService adminContentService) {
        this.adminContentService = adminContentService;
    }

    @GetMapping("/reviews")
    @Operation(summary = "评价列表")
    public ApiResponse<PageResponse<AdminReviewView>> reviews(
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "10") int size
    ) {
        return ApiResponse.ok("获取成功", adminContentService.reviews(page, size));
    }

    @GetMapping("/stock-logs")
    @Operation(summary = "库存流水列表", description = "changeType：1 扣减，2 回补/补货。")
    public ApiResponse<PageResponse<StockLogView>> stockLogs(
            @RequestParam(required = false) Integer changeType,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "10") int size
    ) {
        return ApiResponse.ok("获取成功", adminContentService.stockLogs(changeType, page, size));
    }
}
