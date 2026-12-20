package com.shopping.catalog;

import com.shopping.catalog.CatalogDtos.CategoryNode;
import com.shopping.catalog.CatalogDtos.ProductDetail;
import com.shopping.catalog.CatalogDtos.ProductListItem;
import com.shopping.common.api.ApiResponse;
import com.shopping.common.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "商品浏览", description = "公开的分类、商品列表和商品详情")
public class CatalogController {

    private final CategoryService categoryService;
    private final ProductService productService;

    public CatalogController(CategoryService categoryService, ProductService productService) {
        this.categoryService = categoryService;
        this.productService = productService;
    }

    @GetMapping("/categories")
    @Operation(summary = "分类树")
    public ApiResponse<List<CategoryNode>> categories() {
        return ApiResponse.ok("获取成功", categoryService.tree());
    }

    @GetMapping("/products")
    @Operation(summary = "商品列表", description = "只返回上架商品；支持分类、关键词、价格排序和分页。")
    public ApiResponse<PageResponse<ProductListItem>> products(
            @RequestParam(required = false) Integer categoryId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false, defaultValue = "default") String sort,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "12") int size
    ) {
        return ApiResponse.ok("获取成功", productService.searchPublic(categoryId, keyword, sort, page, size));
    }

    @GetMapping("/products/{productId}")
    @Operation(summary = "商品详情", description = "返回上架商品的规格、图片、评分和评价。")
    public ApiResponse<ProductDetail> productDetail(@PathVariable int productId) {
        return ApiResponse.ok("获取成功", productService.getPublicDetail(productId));
    }
}

