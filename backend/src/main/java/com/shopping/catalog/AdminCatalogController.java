package com.shopping.catalog;

import com.shopping.catalog.CatalogDtos.CategoryCreateRequest;
import com.shopping.catalog.CatalogDtos.CategoryNode;
import com.shopping.catalog.CatalogDtos.CategoryUpdateRequest;
import com.shopping.catalog.CatalogDtos.ProductCreateRequest;
import com.shopping.catalog.CatalogDtos.ProductDetail;
import com.shopping.catalog.CatalogDtos.ProductImage;
import com.shopping.catalog.CatalogDtos.ProductListItem;
import com.shopping.catalog.CatalogDtos.ProductUpdateRequest;
import com.shopping.catalog.CatalogDtos.SkuRequest;
import com.shopping.catalog.CatalogDtos.SkuView;
import com.shopping.common.api.ApiResponse;
import com.shopping.common.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "后台商品管理", description = "分类、商品、规格和图片管理")
@SecurityRequirement(name = "bearerAuth")
public class AdminCatalogController {

    private final CategoryService categoryService;
    private final ProductService productService;

    public AdminCatalogController(CategoryService categoryService, ProductService productService) {
        this.categoryService = categoryService;
        this.productService = productService;
    }

    @GetMapping("/categories")
    @Operation(summary = "分类树")
    public ApiResponse<List<CategoryNode>> categories() {
        return ApiResponse.ok("获取成功", categoryService.tree());
    }

    @PostMapping("/categories")
    @Operation(summary = "新增分类")
    public ApiResponse<CategoryNode> createCategory(@Valid @RequestBody CategoryCreateRequest request) {
        return ApiResponse.ok("分类已新增", categoryService.create(request));
    }

    @PutMapping("/categories/{categoryId}")
    @Operation(summary = "编辑分类")
    public ApiResponse<CategoryNode> updateCategory(
            @PathVariable int categoryId,
            @Valid @RequestBody CategoryUpdateRequest request
    ) {
        return ApiResponse.ok("分类已更新", categoryService.update(categoryId, request));
    }

    @DeleteMapping("/categories/{categoryId}")
    @Operation(summary = "删除分类")
    public ApiResponse<Void> deleteCategory(@PathVariable int categoryId) {
        categoryService.delete(categoryId);
        return ApiResponse.ok("分类已删除", null);
    }

    @GetMapping("/products")
    @Operation(summary = "后台商品列表", description = "包含下架商品，可按状态筛选。")
    public ApiResponse<PageResponse<ProductListItem>> products(
            @RequestParam(required = false) Integer categoryId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false, defaultValue = "default") String sort,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false, defaultValue = "10") int size
    ) {
        return ApiResponse.ok("获取成功", productService.searchAdmin(categoryId, keyword, status, sort, page, size));
    }

    @GetMapping("/products/{productId}")
    @Operation(summary = "后台商品详情")
    public ApiResponse<ProductDetail> productDetail(@PathVariable int productId) {
        return ApiResponse.ok("获取成功", productService.getAdminDetail(productId));
    }

    @PostMapping("/products")
    @Operation(summary = "新增商品及初始规格")
    public ApiResponse<ProductDetail> createProduct(@Valid @RequestBody ProductCreateRequest request) {
        return ApiResponse.ok("商品已新增", productService.create(request));
    }

    @PutMapping("/products/{productId}")
    @Operation(summary = "编辑商品基础信息")
    public ApiResponse<ProductDetail> updateProduct(
            @PathVariable int productId,
            @Valid @RequestBody ProductUpdateRequest request
    ) {
        return ApiResponse.ok("商品已更新", productService.update(productId, request));
    }

    @DeleteMapping("/products/{productId}")
    @Operation(summary = "删除商品", description = "只有没有订单和库存流水的商品可以物理删除。")
    public ApiResponse<Void> deleteProduct(@PathVariable int productId) {
        productService.deleteProduct(productId);
        return ApiResponse.ok("商品已删除", null);
    }

    @PostMapping("/products/{productId}/skus")
    @Operation(summary = "新增规格")
    public ApiResponse<SkuView> addSku(
            @PathVariable int productId,
            @Valid @RequestBody SkuRequest request
    ) {
        return ApiResponse.ok("规格已新增", productService.addSku(productId, request));
    }

    @PutMapping("/products/{productId}/skus/{skuId}")
    @Operation(summary = "编辑规格、价格和库存")
    public ApiResponse<SkuView> updateSku(
            @PathVariable int productId,
            @PathVariable int skuId,
            @Valid @RequestBody SkuRequest request
    ) {
        return ApiResponse.ok("规格已更新", productService.updateSku(productId, skuId, request));
    }

    @DeleteMapping("/products/{productId}/skus/{skuId}")
    @Operation(summary = "删除规格")
    public ApiResponse<Void> deleteSku(@PathVariable int productId, @PathVariable int skuId) {
        productService.deleteSku(productId, skuId);
        return ApiResponse.ok("规格已删除", null);
    }

    @GetMapping("/products/{productId}/images")
    @Operation(summary = "商品图片列表")
    public ApiResponse<List<ProductImage>> listImages(@PathVariable int productId) {
        return ApiResponse.ok("获取成功", productService.listImages(productId));
    }

    @PostMapping(
            value = "/products/{productId}/images",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    @Operation(summary = "上传商品图片", description = "JPG/PNG/WebP，单张不超过 5 MB，每个商品最多 5 张。")
    public ApiResponse<ProductImage> uploadImage(
            @PathVariable int productId,
            @RequestPart("file") MultipartFile file
    ) {
        return ApiResponse.ok("图片已上传", productService.addImage(productId, file));
    }

    @PutMapping("/products/{productId}/images/{imageId}/primary")
    @Operation(summary = "设置主图")
    public ApiResponse<List<ProductImage>> setPrimaryImage(
            @PathVariable int productId,
            @PathVariable int imageId
    ) {
        return ApiResponse.ok("主图已更新", productService.setPrimaryImage(productId, imageId));
    }

    @DeleteMapping("/products/{productId}/images/{imageId}")
    @Operation(summary = "删除图片")
    public ApiResponse<List<ProductImage>> deleteImage(
            @PathVariable int productId,
            @PathVariable int imageId
    ) {
        return ApiResponse.ok("图片已删除", productService.deleteImage(productId, imageId));
    }
}
