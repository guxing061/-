package com.shopping.catalog;

import com.shopping.catalog.CatalogDtos.CategoryCreateRequest;
import com.shopping.catalog.CatalogDtos.CategoryNode;
import com.shopping.catalog.CatalogDtos.CategoryUpdateRequest;
import com.shopping.common.exception.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CategoryService {

    private final JdbcClient jdbcClient;

    public CategoryService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<CategoryNode> tree() {
        List<CategoryRow> rows = jdbcClient.sql("""
                        SELECT cate_id, parent_id, cate_name, sort_order
                        FROM category
                        ORDER BY sort_order ASC, cate_id ASC
                        """)
                .query((rs, rowNum) -> new CategoryRow(
                        rs.getInt("cate_id"),
                        rs.getInt("parent_id"),
                        rs.getString("cate_name"),
                        rs.getInt("sort_order")
                ))
                .list();

        Map<Integer, List<CategoryRow>> childrenByParent = new LinkedHashMap<>();
        for (CategoryRow row : rows) {
            childrenByParent.computeIfAbsent(row.parentId(), key -> new ArrayList<>()).add(row);
        }

        List<CategoryNode> result = new ArrayList<>();
        for (CategoryRow row : childrenByParent.getOrDefault(0, List.of())) {
            result.add(buildNode(row, childrenByParent));
        }
        return result;
    }

    public CategoryNode findNode(int categoryId) {
        CategoryNode node = findInList(tree(), categoryId);
        if (node == null) {
            throw ApiException.notFound("分类不存在");
        }
        return node;
    }

    @Transactional
    public CategoryNode create(CategoryCreateRequest request) {
        String name = request.name().trim();
        int parentId = request.parentId() == null ? 0 : request.parentId();
        int sortOrder = request.sortOrder() == null ? 0 : request.sortOrder();
        if (parentId < 0) {
            throw ApiException.badRequest("父分类编号不正确");
        }
        if (parentId != 0) {
            CategoryRow parent = findRow(parentId)
                    .orElseThrow(() -> ApiException.badRequest("父分类不存在"));
            if (parent.parentId() != 0) {
                throw ApiException.badRequest("分类最多支持两级");
            }
        }
        ensureNameAvailable(parentId, name, null);

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                        INSERT INTO category (parent_id, cate_name, sort_order)
                        VALUES (:parentId, :name, :sortOrder)
                        """)
                .param("parentId", parentId)
                .param("name", name)
                .param("sortOrder", sortOrder)
                .update(keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw ApiException.internal("创建分类后无法读取");
        }
        return findNode(key.intValue());
    }

    @Transactional
    public CategoryNode update(int categoryId, CategoryUpdateRequest request) {
        CategoryRow current = findRow(categoryId)
                .orElseThrow(() -> ApiException.notFound("分类不存在"));
        String name = request.name().trim();
        int sortOrder = request.sortOrder() == null ? current.sortOrder() : request.sortOrder();
        ensureNameAvailable(current.parentId(), name, categoryId);
        jdbcClient.sql("""
                        UPDATE category
                        SET cate_name = :name, sort_order = :sortOrder
                        WHERE cate_id = :categoryId
                        """)
                .param("name", name)
                .param("sortOrder", sortOrder)
                .param("categoryId", categoryId)
                .update();
        return findNode(categoryId);
    }

    @Transactional
    public void delete(int categoryId) {
        findRow(categoryId).orElseThrow(() -> ApiException.notFound("分类不存在"));
        Integer childCount = jdbcClient.sql("SELECT COUNT(*) FROM category WHERE parent_id = :id")
                .param("id", categoryId)
                .query(Integer.class)
                .single();
        Integer productCount = jdbcClient.sql("SELECT COUNT(*) FROM product WHERE cate_id = :id")
                .param("id", categoryId)
                .query(Integer.class)
                .single();
        if ((childCount != null && childCount > 0) || (productCount != null && productCount > 0)) {
            throw ApiException.conflict("分类下存在子分类或商品，不能删除");
        }
        jdbcClient.sql("DELETE FROM category WHERE cate_id = :id")
                .param("id", categoryId)
                .update();
    }

    public void requireLeafCategory(int categoryId) {
        CategoryRow row = findRow(categoryId)
                .orElseThrow(() -> ApiException.badRequest("分类不存在"));
        if (row.parentId() == 0) {
            throw ApiException.badRequest("商品只能挂在二级分类下");
        }
        Integer childCount = jdbcClient.sql("SELECT COUNT(*) FROM category WHERE parent_id = :id")
                .param("id", categoryId)
                .query(Integer.class)
                .single();
        if (childCount != null && childCount > 0) {
            throw ApiException.badRequest("商品只能挂在二级分类下");
        }
    }

    private void ensureNameAvailable(int parentId, String name, Integer excludeId) {
        String sql = """
                SELECT COUNT(*) FROM category
                WHERE parent_id = :parentId AND cate_name = :name
                """ + (excludeId == null ? "" : " AND cate_id <> :excludeId");
        JdbcClient.StatementSpec spec = jdbcClient.sql(sql)
                .param("parentId", parentId)
                .param("name", name);
        if (excludeId != null) {
            spec = spec.param("excludeId", excludeId);
        }
        Integer count = spec.query(Integer.class).single();
        if (count != null && count > 0) {
            throw ApiException.conflict("同一父分类下已存在同名分类");
        }
    }

    private CategoryNode findInList(List<CategoryNode> nodes, int categoryId) {
        for (CategoryNode node : nodes) {
            if (node.id() == categoryId) {
                return node;
            }
            CategoryNode child = findInList(node.children(), categoryId);
            if (child != null) {
                return child;
            }
        }
        return null;
    }

    private CategoryNode buildNode(CategoryRow row, Map<Integer, List<CategoryRow>> childrenByParent) {
        List<CategoryNode> children = new ArrayList<>();
        for (CategoryRow child : childrenByParent.getOrDefault(row.id(), List.of())) {
            children.add(buildNode(child, childrenByParent));
        }
        return new CategoryNode(row.id(), row.name(), row.parentId(), row.sortOrder(), children);
    }

    private java.util.Optional<CategoryRow> findRow(int categoryId) {
        return jdbcClient.sql("""
                        SELECT cate_id, parent_id, cate_name, sort_order
                        FROM category
                        WHERE cate_id = :categoryId
                        """)
                .param("categoryId", categoryId)
                .query((rs, rowNum) -> new CategoryRow(
                        rs.getInt("cate_id"),
                        rs.getInt("parent_id"),
                        rs.getString("cate_name"),
                        rs.getInt("sort_order")
                ))
                .optional();
    }

    private record CategoryRow(int id, int parentId, String name, int sortOrder) {
    }
}
