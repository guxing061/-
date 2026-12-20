package com.shopping.catalog;

import com.shopping.catalog.CatalogDtos.ProductCreateRequest;
import com.shopping.catalog.CatalogDtos.ProductDetail;
import com.shopping.catalog.CatalogDtos.ProductImage;
import com.shopping.catalog.CatalogDtos.ProductListItem;
import com.shopping.catalog.CatalogDtos.ProductUpdateRequest;
import com.shopping.catalog.CatalogDtos.ReviewView;
import com.shopping.catalog.CatalogDtos.SkuRequest;
import com.shopping.catalog.CatalogDtos.SkuView;
import com.shopping.common.api.PageResponse;
import com.shopping.common.exception.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class ProductService {

    private final JdbcClient jdbcClient;
    private final CategoryService categoryService;
    private final ImageStorageService imageStorageService;

    public ProductService(
            JdbcClient jdbcClient,
            CategoryService categoryService,
            ImageStorageService imageStorageService
    ) {
        this.jdbcClient = jdbcClient;
        this.categoryService = categoryService;
        this.imageStorageService = imageStorageService;
    }

    public PageResponse<ProductListItem> searchPublic(
            Integer categoryId, String keyword, String sort, int page, int size
    ) {
        return search(categoryId, keyword, null, sort, page, size, true);
    }

    public PageResponse<ProductListItem> searchAdmin(
            Integer categoryId, String keyword, Integer status, String sort, int page, int size
    ) {
        if (status != null && (status < 0 || status > 1)) {
            throw ApiException.badRequest("商品状态不正确");
        }
        return search(categoryId, keyword, status, sort, page, size, false);
    }

    public ProductDetail getPublicDetail(int productId) {
        ProductBase product = requireProduct(productId);
        if (product.status() != 1) {
            throw ApiException.notFound("商品不存在或已下架");
        }
        return loadDetail(product);
    }

    public ProductDetail getAdminDetail(int productId) {
        return loadDetail(requireProduct(productId));
    }

    @Transactional
    public ProductDetail create(ProductCreateRequest request) {
        categoryService.requireLeafCategory(request.categoryId());
        int status = request.status() == null ? 1 : validateStatus(request.status());
        ensureUniqueSpecs(request.skus(), null, null);
        if (request.skus().isEmpty()) {
            throw ApiException.badRequest("至少需要一个商品规格");
        }

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO product (cate_id, product_name, brand, description, status)
                        VALUES (:categoryId, :productName, :brand, :description, :status)
                        """)
                .param("categoryId", request.categoryId())
                .param("productName", request.productName().trim())
                .param("brand", nullIfBlank(request.brand()))
                .param("description", nullIfBlank(request.description()))
                .param("status", status)
                .update(keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw ApiException.internal("创建商品后无法读取");
        }
        int productId = key.intValue();
        for (SkuRequest sku : request.skus()) {
            insertSku(productId, sku);
        }
        return getAdminDetail(productId);
    }

    @Transactional
    public ProductDetail update(int productId, ProductUpdateRequest request) {
        ProductBase current = requireProduct(productId);
        categoryService.requireLeafCategory(request.categoryId());
        int status = request.status() == null ? current.status() : validateStatus(request.status());
        jdbcClient.sql("""
                        UPDATE product
                        SET cate_id = :categoryId,
                            product_name = :productName,
                            brand = :brand,
                            description = :description,
                            status = :status
                        WHERE product_id = :productId
                        """)
                .param("categoryId", request.categoryId())
                .param("productName", request.productName().trim())
                .param("brand", nullIfBlank(request.brand()))
                .param("description", nullIfBlank(request.description()))
                .param("status", status)
                .param("productId", productId)
                .update();
        return getAdminDetail(productId);
    }

    @Transactional
    public void deleteProduct(int productId) {
        requireProduct(productId);
        Integer orderItemCount = jdbcClient.sql("""
                        SELECT COUNT(*)
                        FROM order_item oi
                        JOIN sku s ON s.sku_id = oi.sku_id
                        WHERE s.product_id = :productId
                        """)
                .param("productId", productId)
                .query(Integer.class)
                .single();
        if (orderItemCount != null && orderItemCount > 0) {
            throw ApiException.conflict("已有订单的商品不能删除，只能下架");
        }
        Integer logCount = jdbcClient.sql("""
                        SELECT COUNT(*)
                        FROM stock_log sl
                        JOIN sku s ON s.sku_id = sl.sku_id
                        WHERE s.product_id = :productId
                        """)
                .param("productId", productId)
                .query(Integer.class)
                .single();
        if (logCount != null && logCount > 0) {
            throw ApiException.conflict("已有库存流水的商品不能删除，请改为下架");
        }

        List<String> imageUrls = jdbcClient.sql("""
                        SELECT image_url FROM product_image WHERE product_id = :productId
                        """)
                .param("productId", productId)
                .query(String.class)
                .list();
        jdbcClient.sql("""
                        DELETE FROM cart_item
                        WHERE sku_id IN (SELECT sku_id FROM sku WHERE product_id = :productId)
                        """)
                .param("productId", productId)
                .update();
        jdbcClient.sql("DELETE FROM sku WHERE product_id = :productId")
                .param("productId", productId)
                .update();
        jdbcClient.sql("DELETE FROM product WHERE product_id = :productId")
                .param("productId", productId)
                .update();
        imageUrls.forEach(imageStorageService::deleteByUrl);
    }

    @Transactional
    public SkuView addSku(int productId, SkuRequest request) {
        requireProduct(productId);
        ensureUniqueSpecs(List.of(request), productId, null);
        int skuId = insertSku(productId, request);
        return new SkuView(skuId, request.spec().trim(), request.price(), request.stock());
    }

    @Transactional
    public SkuView updateSku(int productId, int skuId, SkuRequest request) {
        requireSku(productId, skuId);
        ensureUniqueSpecs(List.of(request), productId, skuId);
        jdbcClient.sql("""
                        UPDATE sku
                        SET spec = :spec, price = :price, stock = :stock
                        WHERE sku_id = :skuId AND product_id = :productId
                        """)
                .param("spec", request.spec().trim())
                .param("price", request.price())
                .param("stock", request.stock())
                .param("skuId", skuId)
                .param("productId", productId)
                .update();
        return new SkuView(skuId, request.spec().trim(), request.price(), request.stock());
    }

    @Transactional
    public void deleteSku(int productId, int skuId) {
        requireSku(productId, skuId);
        Integer skuCount = jdbcClient.sql("""
                        SELECT COUNT(*) FROM sku WHERE product_id = :productId
                        """)
                .param("productId", productId)
                .query(Integer.class)
                .single();
        if (skuCount != null && skuCount <= 1) {
            throw ApiException.conflict("商品至少需要保留一个规格");
        }
        Integer orderItemCount = jdbcClient.sql("""
                        SELECT COUNT(*) FROM order_item WHERE sku_id = :skuId
                        """)
                .param("skuId", skuId)
                .query(Integer.class)
                .single();
        Integer cartCount = jdbcClient.sql("""
                        SELECT COUNT(*) FROM cart_item WHERE sku_id = :skuId
                        """)
                .param("skuId", skuId)
                .query(Integer.class)
                .single();
        Integer reviewCount = jdbcClient.sql("""
                        SELECT COUNT(*) FROM review WHERE sku_id = :skuId
                        """)
                .param("skuId", skuId)
                .query(Integer.class)
                .single();
        Integer logCount = jdbcClient.sql("""
                        SELECT COUNT(*) FROM stock_log WHERE sku_id = :skuId
                        """)
                .param("skuId", skuId)
                .query(Integer.class)
                .single();
        if ((orderItemCount != null && orderItemCount > 0)
                || (cartCount != null && cartCount > 0)
                || (reviewCount != null && reviewCount > 0)
                || (logCount != null && logCount > 0)) {
            throw ApiException.conflict("该规格已有订单、购物车、评价或库存流水，不能删除");
        }
        jdbcClient.sql("DELETE FROM sku WHERE sku_id = :skuId AND product_id = :productId")
                .param("skuId", skuId)
                .param("productId", productId)
                .update();
    }

    public List<ProductImage> listImages(int productId) {
        requireProduct(productId);
        return queryImages(productId);
    }

    @Transactional
    public ProductImage addImage(int productId, MultipartFile file) {
        requireProduct(productId);
        Integer imageCount = jdbcClient.sql("""
                        SELECT COUNT(*) FROM product_image WHERE product_id = :productId
                        """)
                .param("productId", productId)
                .query(Integer.class)
                .single();
        if (imageCount != null && imageCount >= 5) {
            throw ApiException.conflict("每个商品最多 5 张图片");
        }

        String imageUrl = imageStorageService.storeProductImage(file);
        boolean primary = imageCount == null || imageCount == 0;
        Integer maxSort = jdbcClient.sql("""
                        SELECT COALESCE(MAX(sort_order), 0) FROM product_image WHERE product_id = :productId
                        """)
                .param("productId", productId)
                .query(Integer.class)
                .single();
        int sortOrder = (maxSort == null ? 0 : maxSort) + 1;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        try {
            jdbcClient.sql("""
                            INSERT INTO product_image (product_id, image_url, is_primary, sort_order)
                            VALUES (:productId, :imageUrl, :isPrimary, :sortOrder)
                            """)
                    .param("productId", productId)
                    .param("imageUrl", imageUrl)
                    .param("isPrimary", primary)
                    .param("sortOrder", sortOrder)
                    .update(keyHolder);
        } catch (RuntimeException exception) {
            imageStorageService.deleteByUrl(imageUrl);
            throw exception;
        }
        Number key = keyHolder.getKey();
        if (key == null) {
            imageStorageService.deleteByUrl(imageUrl);
            throw ApiException.internal("保存图片记录后无法读取");
        }
        return findImage(productId, key.intValue());
    }

    @Transactional
    public List<ProductImage> setPrimaryImage(int productId, int imageId) {
        requireProduct(productId);
        findImage(productId, imageId);
        jdbcClient.sql("""
                        UPDATE product_image
                        SET is_primary = CASE WHEN image_id = :imageId THEN 1 ELSE 0 END
                        WHERE product_id = :productId
                        """)
                .param("imageId", imageId)
                .param("productId", productId)
                .update();
        return queryImages(productId);
    }

    @Transactional
    public List<ProductImage> deleteImage(int productId, int imageId) {
        requireProduct(productId);
        ProductImage image = findImage(productId, imageId);
        jdbcClient.sql("DELETE FROM product_image WHERE image_id = :imageId AND product_id = :productId")
                .param("imageId", imageId)
                .param("productId", productId)
                .update();
        if (image.primary()) {
            Integer nextImageId = jdbcClient.sql("""
                            SELECT image_id FROM product_image
                            WHERE product_id = :productId
                            ORDER BY sort_order ASC, image_id ASC
                            LIMIT 1
                            """)
                    .param("productId", productId)
                    .query(Integer.class)
                    .optional()
                    .orElse(null);
            if (nextImageId != null) {
                jdbcClient.sql("UPDATE product_image SET is_primary = 1 WHERE image_id = :imageId")
                        .param("imageId", nextImageId)
                        .update();
            }
        }
        imageStorageService.deleteByUrl(image.imageUrl());
        return queryImages(productId);
    }

    private PageResponse<ProductListItem> search(
            Integer categoryId, String keyword, Integer status, String sort, int page, int size, boolean onlyOnSale
    ) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Map<String, Object> params = new HashMap<>();
        StringBuilder where = new StringBuilder(" FROM product p JOIN category c ON c.cate_id = p.cate_id WHERE 1 = 1");
        if (onlyOnSale) {
            where.append(" AND p.status = 1");
        }
        if (status != null) {
            where.append(" AND p.status = :status");
            params.put("status", status);
        }
        if (categoryId != null) {
            where.append("""
                     AND p.cate_id IN (
                         SELECT c2.cate_id FROM category c2
                         WHERE c2.cate_id = :categoryId OR c2.parent_id = :categoryId
                     )
                    """);
            params.put("categoryId", categoryId);
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append("""
                     AND (p.product_name LIKE CONCAT('%', :keyword, '%')
                          OR COALESCE(p.brand, '') LIKE CONCAT('%', :keyword, '%'))
                    """);
            params.put("keyword", keyword.trim());
        }

        Integer total = jdbcClient.sql("SELECT COUNT(*)" + where)
                .params(params)
                .query(Integer.class)
                .single();

        String select = """
                SELECT p.product_id, p.product_name, p.brand, p.description, p.cate_id, c.cate_name, p.status,
                       (SELECT pi.image_url FROM product_image pi
                        WHERE pi.product_id = p.product_id
                        ORDER BY pi.is_primary DESC, pi.sort_order ASC, pi.image_id ASC LIMIT 1) AS image_url,
                       (SELECT COALESCE(MIN(s.price), 0) FROM sku s WHERE s.product_id = p.product_id) AS min_price,
                       (SELECT COALESCE(MAX(s.price), 0) FROM sku s WHERE s.product_id = p.product_id) AS max_price,
                       (SELECT COALESCE(AVG(r.rating), 0) FROM review r
                        JOIN sku sr ON sr.sku_id = r.sku_id
                        WHERE sr.product_id = p.product_id) AS avg_rating,
                       (SELECT COUNT(*) FROM review r
                        JOIN sku sr ON sr.sku_id = r.sku_id
                        WHERE sr.product_id = p.product_id) AS review_count,
                       (SELECT COALESCE(SUM(s.stock), 0) FROM sku s WHERE s.product_id = p.product_id) AS total_stock
                """ + where;

        String orderBy = switch (sort == null ? "" : sort) {
            case "price_asc" -> " ORDER BY min_price ASC, p.product_id DESC";
            case "price_desc" -> " ORDER BY min_price DESC, p.product_id DESC";
            default -> " ORDER BY p.product_id DESC";
        };
        int offset = (safePage - 1) * safeSize;
        List<ProductListItem> content = jdbcClient.sql(select + orderBy + " LIMIT " + offset + ", " + safeSize)
                .params(params)
                .query(ProductService::mapProductListItem)
                .list();
        return PageResponse.of(content, total == null ? 0 : total, safePage, safeSize);
    }

    private ProductDetail loadDetail(ProductBase product) {
        List<SkuView> skus = jdbcClient.sql("""
                        SELECT sku_id, spec, price, stock
                        FROM sku WHERE product_id = :productId ORDER BY sku_id ASC
                        """)
                .param("productId", product.productId())
                .query((rs, rowNum) -> new SkuView(
                        rs.getInt("sku_id"),
                        rs.getString("spec"),
                        rs.getBigDecimal("price"),
                        rs.getInt("stock")
                ))
                .list();
        List<ProductImage> images = queryImages(product.productId());
        List<ReviewView> reviews = jdbcClient.sql("""
                        SELECT r.review_id, u.username, s.spec AS sku_spec, r.rating, r.content, r.create_time
                        FROM review r
                        JOIN sku s ON s.sku_id = r.sku_id
                        JOIN `user` u ON u.user_id = r.user_id
                        WHERE s.product_id = :productId
                        ORDER BY r.create_time DESC, r.review_id DESC
                        """)
                .param("productId", product.productId())
                .query((rs, rowNum) -> new ReviewView(
                        rs.getInt("review_id"),
                        rs.getString("username"),
                        rs.getString("sku_spec"),
                        rs.getInt("rating"),
                        rs.getString("content"),
                        rs.getObject("create_time", java.time.LocalDateTime.class)
                ))
                .list();
        BigDecimal rating = averageRating(reviews);
        return new ProductDetail(
                product.productId(),
                product.productName(),
                product.brand(),
                product.description(),
                product.categoryId(),
                product.categoryName(),
                product.status(),
                skus,
                images,
                rating,
                reviews.size(),
                reviews
        );
    }

    private List<ProductImage> queryImages(int productId) {
        return jdbcClient.sql("""
                        SELECT image_id, image_url, is_primary, sort_order, create_time
                        FROM product_image
                        WHERE product_id = :productId
                        ORDER BY is_primary DESC, sort_order ASC, image_id ASC
                        """)
                .param("productId", productId)
                .query((rs, rowNum) -> new ProductImage(
                        rs.getInt("image_id"),
                        rs.getString("image_url"),
                        rs.getBoolean("is_primary"),
                        rs.getInt("sort_order"),
                        rs.getObject("create_time", java.time.LocalDateTime.class)
                ))
                .list();
    }

    private ProductImage findImage(int productId, int imageId) {
        return jdbcClient.sql("""
                        SELECT image_id, image_url, is_primary, sort_order, create_time
                        FROM product_image
                        WHERE product_id = :productId AND image_id = :imageId
                        """)
                .param("productId", productId)
                .param("imageId", imageId)
                .query((rs, rowNum) -> new ProductImage(
                        rs.getInt("image_id"),
                        rs.getString("image_url"),
                        rs.getBoolean("is_primary"),
                        rs.getInt("sort_order"),
                        rs.getObject("create_time", java.time.LocalDateTime.class)
                ))
                .optional()
                .orElseThrow(() -> ApiException.notFound("图片不存在"));
    }

    private ProductBase requireProduct(int productId) {
        return jdbcClient.sql("""
                        SELECT p.product_id, p.product_name, p.brand, p.description,
                               p.cate_id, c.cate_name, p.status
                        FROM product p
                        JOIN category c ON c.cate_id = p.cate_id
                        WHERE p.product_id = :productId
                        """)
                .param("productId", productId)
                .query((rs, rowNum) -> new ProductBase(
                        rs.getInt("product_id"),
                        rs.getString("product_name"),
                        rs.getString("brand"),
                        rs.getString("description"),
                        rs.getInt("cate_id"),
                        rs.getString("cate_name"),
                        rs.getInt("status")
                ))
                .optional()
                .orElseThrow(() -> ApiException.notFound("商品不存在"));
    }

    private void requireSku(int productId, int skuId) {
        Integer count = jdbcClient.sql("""
                        SELECT COUNT(*) FROM sku WHERE sku_id = :skuId AND product_id = :productId
                        """)
                .param("skuId", skuId)
                .param("productId", productId)
                .query(Integer.class)
                .single();
        if (count == null || count == 0) {
            throw ApiException.notFound("商品规格不存在");
        }
    }

    private int insertSku(int productId, SkuRequest sku) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO sku (product_id, spec, price, stock)
                        VALUES (:productId, :spec, :price, :stock)
                        """)
                .param("productId", productId)
                .param("spec", sku.spec().trim())
                .param("price", sku.price())
                .param("stock", sku.stock())
                .update(keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw ApiException.internal("创建规格后无法读取");
        }
        return key.intValue();
    }

    private void ensureUniqueSpecs(List<SkuRequest> skus, Integer productId, Integer excludeSkuId) {
        Set<String> seen = new HashSet<>();
        for (SkuRequest sku : skus) {
            String normalized = sku.spec().trim().toLowerCase(Locale.ROOT);
            if (!seen.add(normalized)) {
                throw ApiException.conflict("同一商品的规格名称不能重复");
            }
        }
        if (productId == null) {
            return;
        }
        for (SkuRequest sku : skus) {
            String sql = """
                    SELECT COUNT(*) FROM sku
                    WHERE product_id = :productId AND LOWER(spec) = LOWER(:spec)
                    """ + (excludeSkuId == null ? "" : " AND sku_id <> :excludeSkuId");
            JdbcClient.StatementSpec spec = jdbcClient.sql(sql)
                    .param("productId", productId)
                    .param("spec", sku.spec().trim());
            if (excludeSkuId != null) {
                spec = spec.param("excludeSkuId", excludeSkuId);
            }
            Integer count = spec.query(Integer.class).single();
            if (count != null && count > 0) {
                throw ApiException.conflict("同一商品的规格名称不能重复");
            }
        }
    }

    private int validateStatus(int status) {
        if (status != 0 && status != 1) {
            throw ApiException.badRequest("商品状态不正确");
        }
        return status;
    }

    private static ProductListItem mapProductListItem(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        BigDecimal rating = rs.getBigDecimal("avg_rating");
        if (rating == null) {
            rating = BigDecimal.ZERO;
        }
        return new ProductListItem(
                rs.getInt("product_id"),
                rs.getString("product_name"),
                rs.getString("brand"),
                rs.getString("description"),
                rs.getInt("cate_id"),
                rs.getString("cate_name"),
                rs.getInt("status"),
                rs.getString("image_url"),
                rs.getBigDecimal("min_price"),
                rs.getBigDecimal("max_price"),
                rating.setScale(1, RoundingMode.HALF_UP),
                rs.getLong("review_count"),
                rs.getInt("total_stock")
        );
    }

    private static BigDecimal averageRating(List<ReviewView> reviews) {
        if (reviews.isEmpty()) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        int total = 0;
        for (ReviewView review : reviews) {
            total += review.rating();
        }
        return BigDecimal.valueOf(total)
                .divide(BigDecimal.valueOf(reviews.size()), 1, RoundingMode.HALF_UP);
    }

    private static String nullIfBlank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record ProductBase(
            int productId,
            String productName,
            String brand,
            String description,
            int categoryId,
            String categoryName,
            int status
    ) {
    }
}
