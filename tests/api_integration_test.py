#!/usr/bin/env python3
"""Phase 5 API integration checks for the shopping system.

Prerequisites:
  - MySQL is running with a freshly reset demo database
  - backend is running (default http://127.0.0.1:8080)

The checks mutate the database. Run scripts/mysql/reset-database.ps1 -Force
afterwards. API_BASE can override the backend address.
"""

import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from datetime import datetime, timedelta
from pathlib import Path

BASE = os.environ.get("API_BASE", "http://127.0.0.1:8080").rstrip("/")
ROOT = Path(__file__).resolve().parents[1]


class Runner:
    def __init__(self, title):
        self.title = title
        self.passed = 0
        self.failed = []

    def section(self, title):
        print(f"\n-- {title} --")

    def check(self, condition, label, detail=None):
        if condition:
            self.passed += 1
            print(f"PASS  {label}")
        else:
            self.failed.append(label)
            print(f"FAIL  {label}")
            if detail is not None:
                print(json.dumps(detail, ensure_ascii=False)[:2500])

    def finish(self):
        total = self.passed + len(self.failed)
        print(f"\n{self.title}: {self.passed}/{total} checks passed")
        if self.failed:
            print("FAILED CHECKS:")
            for item in self.failed:
                print(" - " + item)
            return 1
        return 0


runner = Runner("API integration")


def call(method, path, body=None, token=None, headers=None):
    request_headers = dict(headers or {})
    data = None
    if body is not None:
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        request_headers["Content-Type"] = "application/json"
    if token:
        request_headers["Authorization"] = "Bearer " + token
    request = urllib.request.Request(BASE + path, data=data, method=method, headers=request_headers)
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            raw = response.read()
            status = response.status
    except urllib.error.HTTPError as error:
        raw = error.read()
        status = error.code
    payload = json.loads(raw.decode("utf-8")) if raw else None
    return status, payload


def data_of(status, payload):
    return payload.get("data") if status and isinstance(payload, dict) else None


def upload_image(product_id, token, filename, local_path):
    boundary = "----phase5" + uuid.uuid4().hex
    file_bytes = Path(local_path).read_bytes()
    head = (
        f"--{boundary}\r\n"
        f'Content-Disposition: form-data; name="file"; filename="{filename}"\r\n'
        "Content-Type: image/png\r\n\r\n"
    ).encode("utf-8")
    tail = f"\r\n--{boundary}--\r\n".encode("utf-8")
    request = urllib.request.Request(
        f"{BASE}/api/admin/products/{product_id}/images",
        data=head + file_bytes + tail,
        method="POST",
        headers={
            "Authorization": "Bearer " + token,
            "Content-Type": f"multipart/form-data; boundary={boundary}",
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return response.status, json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as error:
        raw = error.read()
        return error.code, json.loads(raw.decode("utf-8")) if raw else None


def raw_get(path):
    request = urllib.request.Request(BASE + path)
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return response.status, response.headers, response.read()
    except urllib.error.HTTPError as error:
        return error.code, error.headers, error.read()


def raw_call(method, path, raw_body=b"", token=None, content_type="application/json"):
    headers = {"Content-Type": content_type}
    if token:
        headers["Authorization"] = "Bearer " + token
    request = urllib.request.Request(BASE + path, data=raw_body, method=method, headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            raw = response.read()
            status = response.status
    except urllib.error.HTTPError as error:
        raw = error.read()
        status = error.code
    payload = json.loads(raw.decode("utf-8")) if raw else None
    return status, payload


def find_coupon(coupons, coupon_id):
    return next((item for item in coupons if item["couponId"] == coupon_id), None)


def coupon_payload(row, status=None, threshold=None):
    return {
        "couponName": row["couponName"],
        "threshold": row["threshold"] if threshold is None else threshold,
        "amount": row["amount"],
        "totalCount": row["totalCount"],
        "startTime": row["startTime"],
        "endTime": row["endTime"],
        "status": row["status"] if status is None else status,
    }


if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

runner.section("health and API documentation")
status, payload = call("GET", "/actuator/health")
runner.check(status == 200 and payload == {"status": "UP"}, "actuator health is UP", payload)
status, payload = call("GET", "/v3/api-docs")
runner.check(
    status == 200 and isinstance(payload, dict) and isinstance(payload.get("paths"), dict)
    and len(payload["paths"]) >= 30,
    "OpenAPI document is public and contains the business paths",
    len(payload.get("paths", {})) if isinstance(payload, dict) else payload,
)

runner.section("authentication and profile")
status, payload = call("POST", "/api/auth/login", {"username": "admin", "password": "123456"})
admin_token = data_of(status, payload)["token"]
runner.check(status == 200 and data_of(status, payload)["user"]["role"] == 1, "admin login", payload)
status, payload = call("POST", "/api/auth/login", {"username": "zhangsan", "password": "123456"})
seed_buyer_token = data_of(status, payload)["token"]
runner.check(status == 200 and data_of(status, payload)["user"]["role"] == 0, "seed buyer login", payload)

suffix = str(int(time.time() * 1000))
new_username = "p5buyer_" + suffix
new_password = "Secret456!"
status, payload = call("POST", "/api/auth/register", {
    "username": new_username, "password": "Secret123!", "phone": "13900001234"
})
runner.check(status == 201, "register new buyer", payload)
new_token = data_of(status, payload)["token"]
new_user_id = data_of(status, payload)["user"]["id"]
status, payload = call("PATCH", "/api/auth/me", {"phone": "13900009999"}, token=new_token)
runner.check(status == 200 and data_of(status, payload)["phone"] == "13900009999", "update profile phone", payload)
status, payload = call("POST", "/api/auth/change-password", {
    "currentPassword": "Secret123!", "newPassword": new_password
}, token=new_token)
runner.check(status == 200, "change password", payload)
status, payload = call("POST", "/api/auth/login", {"username": new_username, "password": "Secret123!"})
runner.check(status == 401, "old password is rejected after password change", payload)
status, payload = call("POST", "/api/auth/login", {"username": new_username, "password": new_password})
runner.check(status == 200, "login with new password", payload)
new_token = data_of(status, payload)["token"]
status, payload = call("POST", "/api/auth/register", {
    "username": new_username, "password": "Secret123!"
})
runner.check(status == 409, "duplicate registered username is rejected", payload)
status, payload = call("POST", "/api/auth/register", {
    "username": "p5stopped_" + suffix, "password": "Secret123!"
})
blocked_token = data_of(status, payload)["token"]
runner.check(status == 201, "register second buyer for stopped-coupon check", payload)
status, payload = call("GET", "/api/admin/products", token=new_token)
runner.check(status == 403, "buyer cannot access an admin endpoint", payload)

runner.section("public catalog")
status, payload = call("GET", "/api/categories")
roots = data_of(status, payload)
food = next((item for item in roots if item["id"] == 3), None)
runner.check(
    status == 200 and len(roots) >= 3
    and food is not None and any(child["name"] == "零食" for child in food["children"]),
    "two-level category tree includes the new snack leaf",
    payload,
)
status, payload = call("GET", "/api/products?categoryId=3&sort=default&page=1&size=20")
runner.check(
    status == 200 and data_of(status, payload)["total"] == 2,
    "top-level category filter includes child leaf products",
    payload,
)
status, payload = call("GET", "/api/products?keyword=" + urllib.parse.quote("耳机") + "&page=1&size=12")
runner.check(status == 200 and data_of(status, payload)["total"] == 1, "keyword search", payload)
status, payload = call("GET", "/api/products?sort=price_asc&page=1&size=12")
prices = [item["minPrice"] for item in data_of(status, payload)["content"]]
runner.check(status == 200 and prices == sorted(prices), "price ascending sort", prices)
status, payload = call("GET", "/api/products/1")
product1 = data_of(status, payload)
runner.check(
    status == 200 and len(product1["skus"]) == 2 and len(product1["images"]) == 2,
    "product detail contains SKUs and two seed images",
    payload,
)
status, payload = call("GET", "/api/products/2")
product2 = data_of(status, payload)
runner.check(status == 200, "load product 2 for order checks", payload)
sku3 = next((sku for sku in product2["skus"] if sku["skuId"] == 3), None)
runner.check(sku3 is not None and sku3["stock"] > 0, "SKU 3 is available for ordering", payload)
initial_review_count = product2["reviewCount"]
status, payload = call("GET", "/api/products/5")
product5 = data_of(status, payload)
sku8 = next((sku for sku in product5["skus"] if sku["skuId"] == 8), None) if status == 200 else None
runner.check(sku8 is not None and sku8["stock"] > 0, "SKU 8 is available for orders", payload)
status, payload = call("GET", "/api/products/999999")
runner.check(status == 404, "unknown product returns 404", payload)
status, headers, image_bytes = raw_get("/uploads/products/seed/p1-1.png")
runner.check(
    status == 200 and headers.get("Content-Type", "").startswith("image/png") and len(image_bytes) > 1000,
    "seed image is served from /uploads",
    {"status": status, "type": headers.get("Content-Type"), "bytes": len(image_bytes)},
)

runner.section("addresses")
status, payload = call("POST", "/api/addresses", {
    "receiver": "测试收货人", "phone": "13900001234", "detail": "测试地址一号", "isDefault": True
}, token=new_token)
runner.check(status == 200 and data_of(status, payload)["isDefault"] is True, "create first address is default", payload)
first_addr = data_of(status, payload)["addrId"]
status, payload = call("POST", "/api/addresses", {
    "receiver": "第二收货人", "phone": "13900001235", "detail": "测试地址二号", "isDefault": False
}, token=new_token)
second_addr = data_of(status, payload)["addrId"]
runner.check(status == 200, "create second address", payload)
status, payload = call("PUT", f"/api/addresses/{second_addr}/default", token=new_token)
runner.check(status == 200 and data_of(status, payload)["isDefault"] is True, "set default address", payload)
status, payload = call("PUT", f"/api/addresses/{first_addr}", {
    "receiver": "测试收货人改", "phone": "13900001234", "detail": "测试地址一号改", "isDefault": False
}, token=new_token)
runner.check(status == 200 and data_of(status, payload)["receiver"] == "测试收货人改", "update address", payload)
status, payload = call("DELETE", f"/api/addresses/{second_addr}", token=new_token)
runner.check(status == 200, "delete address", payload)
status, payload = call("GET", "/api/addresses", token=new_token)
remaining = data_of(status, payload)
runner.check(
    status == 200 and len(remaining) == 1 and remaining[0]["isDefault"] is True,
    "remaining address becomes the default",
    payload,
)
status, payload = call("POST", "/api/addresses", {
    "receiver": "错误手机号", "phone": "123", "detail": "临时地址", "isDefault": False
}, token=new_token)
runner.check(status == 400, "invalid address phone is rejected", payload)

runner.section("coupons and stopped receiving rule")
status, payload = call("GET", "/api/admin/coupons?page=1&size=50", token=admin_token)
admin_coupons = data_of(status, payload)["content"]
coupon1 = find_coupon(admin_coupons, 1)
runner.check(status == 200 and coupon1 is not None, "load coupon 1 from admin list", payload)
status, payload = call("GET", "/api/coupons/available", token=new_token)
available = data_of(status, payload)
runner.check(
    status == 200 and any(item["couponId"] == 1 and not item["claimed"] for item in available),
    "coupon 1 is available to a new buyer",
    payload,
)
status, payload = call("POST", "/api/coupons/1/claim", token=new_token)
runner.check(status == 200 and data_of(status, payload)["message"] == "领取成功", "claim coupon 1", payload)
new_uc1 = data_of(status, payload)["ucId"]
status, payload = call("POST", "/api/coupons/1/claim", token=new_token)
runner.check(status == 409, "duplicate claim is rejected", payload)
status, payload = call("GET", "/api/coupons/available", token=new_token)
runner.check(
    status == 200 and any(item["couponId"] == 1 and item["claimed"] for item in data_of(status, payload)),
    "available coupon marks the claimed coupon",
    payload,
)
status, payload = call("GET", "/api/coupons/my", token=new_token)
runner.check(
    status == 200 and any(item["ucId"] == new_uc1 and item["status"] == 0 for item in data_of(status, payload)),
    "my coupons contains the unused claimed coupon",
    payload,
)
status, payload = call("PUT", "/api/admin/coupons/1", coupon_payload(coupon1, status=0), token=admin_token)
runner.check(status == 200 and data_of(status, payload)["status"] == 0, "admin stops receiving coupon 1", payload)
status, payload = call("PUT", "/api/admin/coupons/1", coupon_payload(coupon1, threshold=float(coupon1["threshold"]) + 1), token=admin_token)
runner.check(status == 409, "claimed coupon core threshold cannot be changed", payload)
status, payload = call("GET", "/api/coupons/available", token=new_token)
runner.check(
    status == 200 and not any(item["couponId"] == 1 for item in data_of(status, payload)),
    "stopped coupon is hidden from the claiming center",
    payload,
)
status, payload = call("GET", "/api/coupons/my", token=new_token)
runner.check(
    status == 200 and any(item["ucId"] == new_uc1 and item["status"] == 0 for item in data_of(status, payload)),
    "already claimed coupon remains usable while receiving is stopped",
    payload,
)
status, payload = call("POST", "/api/coupons/1/claim", token=blocked_token)
runner.check(status == 409, "other buyer cannot claim a stopped coupon", payload)

runner.section("cart and order lifecycle with coupon")
status, payload = call("POST", "/api/cart/items", {"skuId": 3, "quantity": 1}, token=new_token)
runner.check(status == 200 and len(data_of(status, payload)) == 1, "add cart item", payload)
cart_id = data_of(status, payload)[0]["cartId"]
status, payload = call("POST", "/api/cart/items", {"skuId": 3, "quantity": 1}, token=new_token)
runner.check(status == 200 and data_of(status, payload)[0]["quantity"] == 2, "adding the same SKU accumulates quantity", payload)
status, payload = call("PUT", f"/api/cart/items/{cart_id}", {"quantity": 1}, token=new_token)
runner.check(status == 200 and data_of(status, payload)[0]["quantity"] == 1, "update cart quantity", payload)
status, payload = call("PUT", f"/api/cart/items/{cart_id}", {"quantity": sku3["stock"] + 1}, token=new_token)
runner.check(status == 409, "cart quantity above stock is rejected", payload)
status, payload = call("GET", "/api/cart", token=new_token)
runner.check(status == 200 and len(data_of(status, payload)) == 1, "rejected quantity does not change cart", payload)
expected_pay = float(sku3["price"]) - float(coupon1["amount"])
status, payload = call("POST", "/api/orders", {
    "addressId": first_addr, "ucId": new_uc1, "items": [{"skuId": 3, "quantity": 1}]
}, token=new_token)
order_id = data_of(status, payload)["orderId"] if status == 200 else None
runner.check(
    status == 200 and abs(float(data_of(status, payload)["payAmount"]) - expected_pay) < 0.001,
    "place order with coupon and expected payable amount",
    payload,
)
order_no = data_of(status, payload)["orderNo"]
status, payload = call("GET", "/api/cart", token=new_token)
runner.check(status == 200 and len(data_of(status, payload)) == 0, "ordered cart item is removed", payload)
status, payload = call("GET", f"/api/orders/{order_id}", token=new_token)
detail = data_of(status, payload)
runner.check(
    status == 200 and detail["status"] == 1 and detail["couponName"] == coupon1["couponName"]
    and detail["receiverAddr"] == "测试地址一号改" and detail["items"][0]["skuId"] == 3
    and detail["items"][0]["productName"] == "青春手机 Lite",
    "order detail stores address, item and coupon snapshots",
    payload,
)
status, payload = call("POST", f"/api/orders/{order_id}/pay", {"payMethod": 2}, token=new_token)
runner.check(
    status == 200 and data_of(status, payload)["status"] == 2
    and data_of(status, payload)["payment"]["status"] == 1,
    "simulated payment succeeds",
    payload,
)
status, payload = call("POST", f"/api/orders/{order_id}/pay", {"payMethod": 2}, token=new_token)
runner.check(status == 409, "duplicate payment is rejected", payload)
status, payload = call("POST", f"/api/orders/{order_id}/confirm", token=new_token)
runner.check(status == 409, "cannot confirm an unshipped order", payload)
status, payload = call("GET", f"/api/admin/orders?orderNo={urllib.parse.quote(order_no)}&status=2&page=1&size=10", token=admin_token)
runner.check(
    status == 200 and any(item["orderId"] == order_id for item in data_of(status, payload)["content"]),
    "admin can filter orders by number and status",
    payload,
)
status, payload = call("GET", f"/api/admin/orders/{order_id}", token=admin_token)
runner.check(
    status == 200 and data_of(status, payload)["username"] == new_username,
    "admin order detail includes the buyer",
    payload,
)
status, payload = call("POST", f"/api/admin/orders/{order_id}/ship", token=admin_token)
runner.check(status == 200 and data_of(status, payload)["status"] == 3, "admin ships the order", payload)
status, payload = call("POST", f"/api/orders/{order_id}/confirm", token=new_token)
runner.check(status == 200 and data_of(status, payload)["status"] == 4, "buyer confirms receipt", payload)
status, payload = call("POST", f"/api/orders/{order_id}/reviews", {
    "skuId": 3, "rating": 5, "content": "Phase5 API integration review " + suffix
}, token=new_token)
runner.check(status == 200, "buyer creates a review", payload)
status, payload = call("POST", f"/api/orders/{order_id}/reviews", {
    "skuId": 3, "rating": 4, "content": "duplicate"
}, token=new_token)
runner.check(status == 409, "duplicate review is rejected", payload)
status, payload = call("POST", f"/api/orders/{order_id}/reviews", {
    "skuId": 1, "rating": 4, "content": "not in this order"
}, token=new_token)
runner.check(status == 400, "review of a SKU not in the order is rejected", payload)
status, payload = call("GET", "/api/products/2")
runner.check(
    status == 200 and data_of(status, payload)["reviewCount"] == initial_review_count + 1,
    "product review count increases after review",
    payload,
)
status, payload = call("GET", f"/api/orders/{order_id}", token=new_token)
runner.check(
    status == 200 and data_of(status, payload)["items"][0]["reviewed"] is True,
    "order item is marked reviewed",
    payload,
)
status, payload = call("GET", "/api/orders?status=4&page=1&size=10", token=new_token)
runner.check(
    status == 200 and any(item["orderId"] == order_id for item in data_of(status, payload)["content"]),
    "buyer order list can filter by completed status",
    payload,
)
status, payload = call("GET", "/api/coupons/my", token=new_token)
runner.check(
    status == 200 and any(item["ucId"] == new_uc1 and item["status"] == 1 for item in data_of(status, payload)),
    "used coupon is marked used",
    payload,
)
status, payload = call("GET", "/api/admin/reviews?page=1&size=20", token=admin_token)
runner.check(
    status == 200 and any(item["reviewId"] for item in data_of(status, payload)["content"]),
    "admin review list is available",
    payload,
)
status, payload = call("PUT", "/api/admin/coupons/1", coupon_payload(coupon1, status=1), token=admin_token)
runner.check(status == 200 and data_of(status, payload)["status"] == 1, "admin restores receiving coupon 1", payload)

runner.section("cancellation and coupon return")
status, payload = call("GET", "/api/products/5")
sku8_stock_before = next(sku["stock"] for sku in data_of(status, payload)["skus"] if sku["skuId"] == 8)
status, payload = call("POST", "/api/coupons/2/claim", token=new_token)
runner.check(status == 200, "claim coupon 2 for the cancellation check", payload)
second_uc = data_of(status, payload)["ucId"] if status == 200 else None
status, payload = call("POST", "/api/orders", {
    "addressId": first_addr, "ucId": second_uc, "items": [{"skuId": 8, "quantity": 2}]
}, token=new_token)
cancel_order_id = data_of(status, payload)["orderId"]
runner.check(status == 200, "place an order for cancellation", payload)
status, payload = call("POST", f"/api/orders/{cancel_order_id}/cancel", token=new_token)
runner.check(status == 200 and data_of(status, payload)["status"] == 5, "cancel a pending order", payload)
status, payload = call("GET", "/api/coupons/my", token=new_token)
runner.check(
    status == 200 and any(item["ucId"] == second_uc and item["status"] == 0 for item in data_of(status, payload)),
    "cancelled order returns the coupon",
    payload,
)
status, payload = call("GET", "/api/products/5")
sku8_stock_after = next(sku["stock"] for sku in data_of(status, payload)["skus"] if sku["skuId"] == 8)
runner.check(sku8_stock_after == sku8_stock_before, "cancelled order returns stock", sku8_stock_before)

runner.section("paid refund and cart clear")
status, payload = call("GET", "/api/products/5")
sku8_stock_before = next(sku["stock"] for sku in data_of(status, payload)["skus"] if sku["skuId"] == 8)
status, payload = call("POST", "/api/orders", {
    "addressId": first_addr, "ucId": None, "items": [{"skuId": 8, "quantity": 1}]
}, token=new_token)
refund_order_id = data_of(status, payload)["orderId"]
status, payload = call("POST", f"/api/orders/{refund_order_id}/pay", {"payMethod": 3}, token=new_token)
runner.check(status == 200 and data_of(status, payload)["status"] == 2, "pay an order for refund", payload)
status, payload = call("POST", f"/api/orders/{refund_order_id}/cancel", token=new_token)
runner.check(
    status == 200 and data_of(status, payload)["status"] == 6
    and data_of(status, payload)["payment"]["status"] == 2 and data_of(status, payload)["refundTime"] is not None,
    "buyer refunds a paid unshipped order",
    payload,
)
status, payload = call("GET", "/api/products/5")
sku8_stock_after = next(sku["stock"] for sku in data_of(status, payload)["skus"] if sku["skuId"] == 8)
runner.check(sku8_stock_after == sku8_stock_before, "refund returns stock", sku8_stock_before)
status, payload = call("POST", f"/api/admin/orders/{refund_order_id}/ship", token=admin_token)
runner.check(status == 409, "a refunded order cannot be shipped", payload)
status, payload = call("POST", "/api/cart/items", {"skuId": 8, "quantity": 1}, token=new_token)
runner.check(status == 200, "add an item before clearing cart", payload)
status, payload = call("DELETE", "/api/cart", token=new_token)
runner.check(status == 200 and len(data_of(status, payload)) == 0, "clear the cart", payload)

runner.section("admin category, product, SKU and image management")
status, payload = call("POST", "/api/admin/categories", {
    "name": "Phase5_Cat_" + suffix, "parentId": 2, "sortOrder": 99
}, token=admin_token)
runner.check(status == 200, "create a second-level category", payload)
test_category_id = data_of(status, payload)["id"]
status, payload = call("PUT", f"/api/admin/categories/{test_category_id}", {
    "name": "Phase5_Cat_updated_" + suffix, "sortOrder": 98
}, token=admin_token)
runner.check(status == 200 and data_of(status, payload)["name"].startswith("Phase5_Cat_updated_"), "update category", payload)
status, payload = call("POST", "/api/admin/categories", {
    "name": "Phase5_Third_" + suffix, "parentId": test_category_id, "sortOrder": 1
}, token=admin_token)
runner.check(status == 400, "third-level category is rejected", payload)
status, payload = call("POST", "/api/admin/products", {
    "productName": "Phase5_Product_" + suffix, "categoryId": 2,
    "brand": "Phase5 Brand", "description": "root category should be rejected", "status": 1,
    "skus": [{"spec": "A", "price": 10, "stock": 5}]
}, token=admin_token)
runner.check(status == 400, "product directly under a top-level category is rejected", payload)
status, payload = call("POST", "/api/admin/products", {
    "productName": "Phase5_Product_" + suffix, "categoryId": test_category_id,
    "brand": "Phase5 Brand", "description": "API integration product", "status": 1,
    "skus": [{"spec": "A", "price": 10.00, "stock": 5}, {"spec": "B", "price": 12.00, "stock": 3}]
}, token=admin_token)
runner.check(status == 200 and len(data_of(status, payload)["skus"]) == 2, "create a product with initial SKUs", payload)
test_product_id = data_of(status, payload)["productId"]
status, payload = call("DELETE", f"/api/admin/categories/{test_category_id}", token=admin_token)
runner.check(status == 409, "category with a product cannot be deleted", payload)
status, payload = call("GET", "/api/admin/products?keyword=Phase5_Product_" + suffix + "&status=1&page=1&size=10", token=admin_token)
runner.check(
    status == 200 and any(item["productId"] == test_product_id for item in data_of(status, payload)["content"]),
    "admin product list supports keyword and status filtering",
    payload,
)
status, payload = call("GET", f"/api/admin/products/{test_product_id}", token=admin_token)
runner.check(status == 200 and data_of(status, payload)["categoryId"] == test_category_id, "admin product detail", payload)
status, payload = call("POST", f"/api/admin/products/{test_product_id}/skus", {
    "spec": "C", "price": 15.00, "stock": 2
}, token=admin_token)
runner.check(status == 200, "add SKU", payload)
test_sku_id = data_of(status, payload)["skuId"]
status, payload = call("DELETE", f"/api/admin/products/{test_product_id}/skus/{test_sku_id}", token=admin_token)
runner.check(status == 200, "delete an unreferenced SKU", payload)
status, payload = call("PUT", f"/api/admin/products/{test_product_id}", {
    "productName": "Phase5_Product_updated_" + suffix, "categoryId": test_category_id,
    "brand": "Phase5 Brand", "description": "API integration product updated", "status": 1
}, token=admin_token)
runner.check(
    status == 200 and data_of(status, payload)["productName"].startswith("Phase5_Product_updated_"),
    "update product basic information",
    payload,
)
image_path = ROOT / "uploads" / "products" / "seed" / "p4-2.png"
status, payload = upload_image(test_product_id, admin_token, "seed-p4-2.png", image_path)
runner.check(status == 200 and data_of(status, payload)["primary"] is True, "upload first image", payload)
image_1 = data_of(status, payload)["imageId"]
status, payload = upload_image(test_product_id, admin_token, "seed-p4-2.png", image_path)
runner.check(status == 200 and data_of(status, payload)["primary"] is False, "upload second image", payload)
image_2 = data_of(status, payload)["imageId"]
status, payload = call("GET", f"/api/admin/products/{test_product_id}/images", token=admin_token)
runner.check(status == 200 and len(data_of(status, payload)) == 2, "get product image list", payload)
status, payload = call("PUT", f"/api/admin/products/{test_product_id}/images/{image_2}/primary", token=admin_token)
runner.check(
    status == 200 and any(item["imageId"] == image_2 and item["primary"] for item in data_of(status, payload)),
    "set primary image",
    payload,
)
status, payload = call("DELETE", f"/api/admin/products/{test_product_id}/images/{image_1}", token=admin_token)
runner.check(status == 200 and len(data_of(status, payload)) == 1, "delete a non-primary image", payload)
status, payload = call("DELETE", f"/api/admin/products/{test_product_id}/images/{image_2}", token=admin_token)
runner.check(status == 200 and len(data_of(status, payload)) == 0, "delete the last image", payload)
status, payload = call("DELETE", "/api/admin/products/1", token=admin_token)
runner.check(status == 409, "product with order history cannot be deleted", payload)
status, payload = call("DELETE", f"/api/admin/products/{test_product_id}", token=admin_token)
runner.check(status == 200, "delete an orderless product", payload)
status, payload = call("DELETE", f"/api/admin/categories/{test_category_id}", token=admin_token)
runner.check(status == 200, "delete an empty category", payload)

runner.section("stock, admin coupon, review and report endpoints")
status, payload = call("GET", "/api/admin/stock-logs?changeType=2&page=1&size=50", token=admin_token)
logs_before = {item["logId"] for item in data_of(status, payload)["content"]} if status == 200 else set()
status, payload = call("GET", "/api/products/1")
seed_sku1 = next(sku for sku in data_of(status, payload)["skus"] if sku["skuId"] == 1)
status, payload = call("PUT", "/api/admin/products/1/skus/1", {
    "spec": seed_sku1["spec"], "price": seed_sku1["price"], "stock": seed_sku1["stock"] + 1
}, token=admin_token)
runner.check(status == 200, "update an existing SKU stock", payload)
status, payload = call("GET", "/api/admin/stock-logs?changeType=2&page=1&size=50", token=admin_token)
stock_logs = data_of(status, payload)["content"]
runner.check(
    status == 200 and any(
        item["logId"] not in logs_before and item["skuId"] == 1 and item["changeCount"] == 1
        for item in stock_logs
    ),
    "SKU stock update writes a stock log",
    payload,
)
now = datetime.now()
status, payload = call("POST", "/api/admin/coupons", {
    "couponName": "Phase5_Coupon_" + suffix, "threshold": 50.00, "amount": 5.00,
    "totalCount": 10, "startTime": (now - timedelta(days=1)).strftime("%Y-%m-%dT%H:%M:%S"),
    "endTime": (now + timedelta(days=10)).strftime("%Y-%m-%dT%H:%M:%S"), "status": 1
}, token=admin_token)
runner.check(status == 200, "admin creates a coupon", payload)
test_coupon_id = data_of(status, payload)["couponId"]
status, payload = call("PUT", f"/api/admin/coupons/{test_coupon_id}", {
    "couponName": "Phase5_Coupon_updated_" + suffix, "threshold": 50.00, "amount": 5.00,
    "totalCount": 10, "startTime": (now - timedelta(days=1)).strftime("%Y-%m-%dT%H:%M:%S"),
    "endTime": (now + timedelta(days=10)).strftime("%Y-%m-%dT%H:%M:%S"), "status": 0
}, token=admin_token)
runner.check(status == 200 and data_of(status, payload)["status"] == 0, "admin updates an unclaimed coupon", payload)
status, payload = call("DELETE", f"/api/admin/coupons/{test_coupon_id}", token=admin_token)
runner.check(status == 200, "admin deletes an unclaimed coupon", payload)
status, payload = call("DELETE", "/api/admin/coupons/1", token=admin_token)
runner.check(status == 409, "claimed coupon cannot be deleted", payload)
date_start = (now - timedelta(days=30)).strftime("%Y-%m-%d")
date_end = now.strftime("%Y-%m-%d")
status, payload = call("GET", f"/api/admin/reports/top-products?startDate={date_start}&endDate={date_end}&limit=10", token=admin_token)
top_products = data_of(status, payload) if status == 200 else []
runner.check(
    status == 200 and isinstance(top_products, list) and len(top_products) >= 1
    and all(top_products[i]["unitsSold"] >= top_products[i + 1]["unitsSold"] for i in range(len(top_products) - 1)),
    "top products report is sorted by units",
    payload,
)
status, payload = call("GET", f"/api/admin/reports/repurchase?startDate={date_start}&endDate={date_end}", token=admin_token)
runner.check(
    status == 200 and all(key in data_of(status, payload) for key in ("totalCustomers", "repeatCustomers", "repurchaseRate")),
    "repurchase report is available",
    payload,
)
status, payload = call("GET", f"/api/admin/reports/sales?startDate={date_start}&endDate={date_end}&granularity=day", token=admin_token)
runner.check(status == 200 and len(data_of(status, payload)) >= 1, "sales report by day", payload)
status, payload = call("GET", f"/api/admin/reports/sales?startDate={date_start}&endDate={date_end}&granularity=month", token=admin_token)
runner.check(status == 200, "sales report by month", payload)
status, payload = call("GET", f"/api/admin/reports/sales?startDate={date_start}&endDate={date_end}&granularity=week", token=admin_token)
runner.check(status == 400, "invalid report granularity is rejected", payload)
status, payload = call("GET", "/api/admin/stock-logs?page=1&size=10", token=admin_token)
runner.check(status == 200 and data_of(status, payload)["total"] >= 1, "admin stock log list", payload)
status, payload = call("GET", "/api/admin/reviews?page=1&size=10", token=admin_token)
runner.check(status == 200 and data_of(status, payload)["total"] >= 1, "admin review list", payload)

runner.section("cross-user read check")
status, payload = call("GET", f"/api/orders/{order_id}", token=seed_buyer_token)
runner.check(status == 404, "another buyer cannot read an order", payload)

runner.section("malformed request handling")
status, payload = call("GET", "/api/products/abc")
runner.check(
    status == 400 and payload["code"] == "VALIDATION_ERROR" and payload["success"] is False,
    "non-numeric product id returns a unified 400",
    payload,
)
status, payload = call("GET", "/api/products?page=abc")
runner.check(status == 400 and payload["code"] == "VALIDATION_ERROR", "non-numeric page returns a unified 400", payload)
status, payload = call("GET", "/api/admin/orders?status=abc", token=admin_token)
runner.check(status == 400 and payload["code"] == "VALIDATION_ERROR", "non-numeric admin filter returns a unified 400", payload)
status, payload = raw_call("POST", "/api/auth/login", b"plain", content_type="text/plain")
runner.check(status == 415 and payload["code"] == "UNSUPPORTED_MEDIA_TYPE", "unsupported content type returns a unified 415", payload)
status, payload = raw_call("POST", "/api/admin/products", b"{", token=admin_token)
runner.check(status == 400 and payload["code"] == "REQUEST_BODY_INVALID", "invalid JSON returns a unified 400", payload)

sys.exit(runner.finish())
