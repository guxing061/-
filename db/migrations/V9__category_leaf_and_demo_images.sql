-- Keep the two-level category rule consistent for the seed catalog and attach
-- generated demo images. The image files live under uploads/products/seed.

INSERT INTO category (cate_id, parent_id, cate_name, sort_order)
VALUES (7, 3, '零食', 1);

UPDATE product SET cate_id = 7 WHERE product_id IN (6, 7);

INSERT INTO product_image (product_id, image_url, is_primary, sort_order) VALUES
    (1, '/uploads/products/seed/p1-1.png', 1, 1),
    (1, '/uploads/products/seed/p1-2.png', 0, 2),
    (2, '/uploads/products/seed/p2-1.png', 1, 1),
    (2, '/uploads/products/seed/p2-2.png', 0, 2),
    (3, '/uploads/products/seed/p3-1.png', 1, 1),
    (3, '/uploads/products/seed/p3-2.png', 0, 2),
    (4, '/uploads/products/seed/p4-1.png', 1, 1),
    (4, '/uploads/products/seed/p4-2.png', 0, 2),
    (5, '/uploads/products/seed/p5-1.png', 1, 1),
    (5, '/uploads/products/seed/p5-2.png', 0, 2),
    (6, '/uploads/products/seed/p6-1.png', 1, 1),
    (6, '/uploads/products/seed/p6-2.png', 0, 2),
    (7, '/uploads/products/seed/p7-1.png', 1, 1),
    (7, '/uploads/products/seed/p7-2.png', 0, 2);

