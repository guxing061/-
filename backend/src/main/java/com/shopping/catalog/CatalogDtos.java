package com.shopping.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record CategoryNode(
            int id,
            String name,
            int parentId,
            int sortOrder,
            List<CategoryNode> children
    ) {
    }

    public record CategoryCreateRequest(
            @NotBlank(message = "分类名称不能为空")
            @Size(max = 50, message = "分类名称不能超过 50 个字符")
            String name,
            Integer parentId,
            Integer sortOrder
    ) {
    }

    public record CategoryUpdateRequest(
            @NotBlank(message = "分类名称不能为空")
            @Size(max = 50, message = "分类名称不能超过 50 个字符")
            String name,
            Integer sortOrder
    ) {
    }

    public record SkuView(
            int skuId,
            String spec,
            BigDecimal price,
            int stock
    ) {
    }

    public record ProductImage(
            int imageId,
            String imageUrl,
            boolean primary,
            int sortOrder,
            LocalDateTime createTime
    ) {
    }

    public record ReviewView(
            int reviewId,
            String username,
            String skuSpec,
            int rating,
            String content,
            LocalDateTime createTime
    ) {
    }

    public record ProductListItem(
            int productId,
            String productName,
            String brand,
            String description,
            int categoryId,
            String categoryName,
            int status,
            String imageUrl,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            BigDecimal rating,
            long reviewCount,
            int totalStock
    ) {
    }

    public record ProductDetail(
            int productId,
            String productName,
            String brand,
            String description,
            int categoryId,
            String categoryName,
            int status,
            List<SkuView> skus,
            List<ProductImage> images,
            BigDecimal rating,
            long reviewCount,
            List<ReviewView> reviews
    ) {
    }

    public record SkuRequest(
            @NotBlank(message = "规格不能为空")
            @Size(max = 50, message = "规格不能超过 50 个字符")
            String spec,

            @NotNull(message = "价格不能为空")
            @DecimalMin(value = "0.00", message = "价格不能小于 0")
            BigDecimal price,

            @NotNull(message = "库存不能为空")
            @Min(value = 0, message = "库存不能小于 0")
            Integer stock
    ) {
    }

    public record ProductCreateRequest(
            @NotBlank(message = "商品名称不能为空")
            @Size(max = 100, message = "商品名称不能超过 100 个字符")
            String productName,

            @NotNull(message = "所属分类不能为空")
            Integer categoryId,

            @Size(max = 50, message = "品牌不能超过 50 个字符")
            String brand,

            @Size(max = 500, message = "描述不能超过 500 个字符")
            String description,

            @Min(value = 0, message = "状态值不正确")
            @Max(value = 1, message = "状态值不正确")
            Integer status,

            @NotEmpty(message = "至少需要一个商品规格")
            @Valid
            List<SkuRequest> skus
    ) {
    }

    public record ProductUpdateRequest(
            @NotBlank(message = "商品名称不能为空")
            @Size(max = 100, message = "商品名称不能超过 100 个字符")
            String productName,

            @NotNull(message = "所属分类不能为空")
            Integer categoryId,

            @Size(max = 50, message = "品牌不能超过 50 个字符")
            String brand,

            @Size(max = 500, message = "描述不能超过 500 个字符")
            String description,

            @Min(value = 0, message = "状态值不正确")
            @Max(value = 1, message = "状态值不正确")
            Integer status
    ) {
    }
}

