#!/usr/bin/env python3
"""Phase 5 permission and security checks.

Prerequisites:
  - MySQL is running with a freshly reset demo database
  - backend is running (default http://127.0.0.1:8080)

The checks mutate the database and temporarily upload product images.
Run scripts/mysql/reset-database.ps1 -Force afterwards.
"""

import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from pathlib import Path

BASE = os.environ.get("API_BASE", "http://127.0.0.1:8080").rstrip("/")
ROOT = Path(__file__).resolve().parents[1]
SEED_PNG = ROOT / "uploads" / "products" / "seed" / "p4-2.png"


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
                print(json.dumps(detail, ensure_ascii=False, default=str)[:2500])

    def finish(self):
        total = self.passed + len(self.failed)
        print(f"\n{self.title}: {self.passed}/{total} checks passed")
        if self.failed:
            print("FAILED CHECKS:")
            for item in self.failed:
                print(" - " + item)
            return 1
        return 0


runner = Runner("Permission and security")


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


def raw_request(method, path, headers=None, data=None):
    request = urllib.request.Request(BASE + path, data=data, method=method, headers=headers or {})
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return response.status, response.headers, response.read()
    except urllib.error.HTTPError as error:
        return error.code, error.headers, error.read()


def data_of(status, payload):
    return payload.get("data") if status and isinstance(payload, dict) else None


def login(username, password):
    status, payload = call("POST", "/api/auth/login", {"username": username, "password": password})
    if status != 200:
        raise RuntimeError(f"login failed for {username}: {status} {payload}")
    data = data_of(status, payload)
    return data["token"], data["user"]


def register(username, password, extra=None):
    body = {"username": username, "password": password}
    if extra:
        body.update(extra)
    status, payload = call("POST", "/api/auth/register", body)
    return status, payload


def multipart_upload(product_id, token, filename, content, content_type="image/png", field="file", include_file=True):
    boundary = "----phase5sec" + uuid.uuid4().hex
    parts = []
    if include_file:
        parts.append(
            (
                f"--{boundary}\r\n"
                f'Content-Disposition: form-data; name="{field}"; filename="{filename}"\r\n'
                f"Content-Type: {content_type}\r\n\r\n"
            ).encode("utf-8")
            + content
            + b"\r\n"
        )
    else:
        parts.append(
            (
                f"--{boundary}\r\n"
                "Content-Disposition: form-data; name=\"other\"\r\n\r\n"
                "value\r\n"
            ).encode("utf-8")
        )
    parts.append(f"--{boundary}--\r\n".encode("utf-8"))
    body = b"".join(parts)
    headers = {
        "Authorization": "Bearer " + token,
        "Content-Type": f"multipart/form-data; boundary={boundary}",
    }
    request = urllib.request.Request(
        f"{BASE}/api/admin/products/{product_id}/images",
        data=body,
        method="POST",
        headers=headers,
    )
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            raw = response.read()
            status = response.status
            response_headers = response.headers
    except urllib.error.HTTPError as error:
        raw = error.read()
        status = error.code
        response_headers = error.headers
    payload = None
    if raw:
        try:
            payload = json.loads(raw.decode("utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError):
            payload = raw.decode("utf-8", "replace")
    return status, payload, response_headers, raw


if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

suffix = str(int(time.time() * 1000))
username_a = "p5sec_a_" + suffix
username_b = "p5sec_b_" + suffix
password = "Secret123!"

runner.section("test principals")
admin_token, admin_user = login("admin", "123456")
runner.check(admin_user["role"] == 1, "admin login and role", admin_user)
status, payload = register(username_a, password)
token_a = data_of(status, payload)["token"]
user_a = data_of(status, payload)["user"]
runner.check(status == 201 and user_a["role"] == 0, "buyer A registration", payload)
status, payload = register(username_b, password)
token_b = data_of(status, payload)["token"]
user_b = data_of(status, payload)["user"]
runner.check(status == 201 and user_b["role"] == 0, "buyer B registration", payload)

runner.section("authentication and token handling")
protected_paths = [
    ("/api/auth/me", "GET"),
    ("/api/addresses", "GET"),
    ("/api/cart", "GET"),
    ("/api/orders", "GET"),
    ("/api/coupons/my", "GET"),
    ("/api/admin/products", "GET"),
]
for path, method in protected_paths:
    status, payload = call(method, path)
    runner.check(status == 401 and isinstance(payload, dict) and payload.get("success") is False,
                 f"no token denies {method} {path}", payload)
status, payload = call("GET", "/api/auth/me", token="not-a-jwt")
runner.check(status == 401, "malformed JWT is rejected", payload)
parts = token_a.split(".")
signature = parts[2]
position = len(signature) // 2
replacement = "A" if signature[position] != "A" else "B"
tampered_signature = signature[:position] + replacement + signature[position + 1:]
tampered = ".".join(parts[:2] + [tampered_signature])
status, payload = call("GET", "/api/auth/me", token=tampered)
runner.check(status == 401, "tampered JWT signature is rejected", payload)
status, payload = call("GET", "/api/categories")
runner.check(status == 200, "public category tree remains public", payload)
status, payload = call("GET", "/api/products/1")
runner.check(status == 200, "public product detail remains public", payload)

runner.section("mass-assignment and role escalation")
role_username = "p5sec_role_" + suffix
status, payload = register(role_username, password, {"role": 1, "id": 1})
role_escalated = False
if status == 201:
    role_escalated = data_of(status, payload)["user"]["role"] != 0
runner.check(status in (400, 201) and not role_escalated,
             "register payload cannot create an admin account", payload)
status, payload = call(
    "PATCH",
    "/api/auth/me",
    {"phone": "13900001111", "role": 1, "username": "hacked"},
    token=token_a,
)
runner.check(status in (200, 400), "profile update with extra fields is handled", payload)
status, payload = call("GET", "/api/auth/me", token=token_a)
me_a = data_of(status, payload)
runner.check(
    status == 200 and me_a["role"] == 0 and me_a["username"] == username_a,
    "profile update cannot change role or username",
    payload,
)

runner.section("buyer is denied every admin area")
admin_calls = [
    ("GET", "/api/admin/categories", None),
    ("POST", "/api/admin/categories", {"name": "x", "parentId": 2, "sortOrder": 1}),
    ("GET", "/api/admin/products", None),
    ("POST", "/api/admin/products", {"productName": "x"}),
    ("PUT", "/api/admin/products/1/skus/1", {"spec": "x", "price": 1, "stock": 1}),
    ("DELETE", "/api/admin/products/1", None),
    ("GET", "/api/admin/coupons", None),
    ("POST", "/api/admin/coupons", {"couponName": "x"}),
    ("PUT", "/api/admin/coupons/1", {"couponName": "x"}),
    ("GET", "/api/admin/orders", None),
    ("POST", "/api/admin/orders/1/ship", None),
    ("GET", "/api/admin/reviews", None),
    ("GET", "/api/admin/stock-logs", None),
    ("GET", "/api/admin/reports/top-products", None),
    ("GET", "/api/admin/reports/repurchase", None),
    ("GET", "/api/admin/reports/sales", None),
]
for method, path, body in admin_calls:
    status, payload = call(method, path, body, token=token_a)
    runner.check(
        status == 403 and isinstance(payload, dict) and payload.get("success") is False,
        f"buyer denied {method} {path}",
        payload,
    )

runner.section("CORS and security headers")
status, headers, _ = raw_request("OPTIONS", "/api/products", headers={
    "Origin": "http://127.0.0.1:5173",
    "Access-Control-Request-Method": "GET",
})
runner.check(
    status == 200 and headers.get("Access-Control-Allow-Origin") == "http://127.0.0.1:5173",
    "allowed origin preflight succeeds",
    {"status": status, "allow": headers.get("Access-Control-Allow-Origin")},
)
status, headers, _ = raw_request("OPTIONS", "/api/products", headers={
    "Origin": "http://evil.example",
    "Access-Control-Request-Method": "GET",
})
runner.check(
    status in (400, 403) and headers.get("Access-Control-Allow-Origin") != "http://evil.example",
    "disallowed origin preflight is rejected",
    {"status": status, "allow": headers.get("Access-Control-Allow-Origin")},
)
status, headers, _ = raw_request("GET", "/api/products")
runner.check(
    status == 200 and headers.get("X-Content-Type-Options") == "nosniff"
    and headers.get("X-Frame-Options") == "DENY",
    "browser security headers are present",
    {"nosniff": headers.get("X-Content-Type-Options"), "frame": headers.get("X-Frame-Options")},
)

runner.section("SQL-injection style inputs")
status, payload = call("GET", "/api/products?keyword=" + urllib.parse.quote("' OR 1=1 -- "))
runner.check(status == 200, "quoted keyword is safely parameterised", payload)
status, payload = call("GET", "/api/products?sort=" + urllib.parse.quote("price_asc; DROP TABLE product"))
runner.check(status == 200, "unknown sort value is safely ignored", payload)
status, payload = call("POST", "/api/auth/login", {"username": "' OR '1'='1", "password": "x"})
runner.check(status == 401, "quoted login username returns invalid credentials", payload)

runner.section("address ownership")
status, payload = call("POST", "/api/addresses", {
    "receiver": "安全测试A", "phone": "13900001111", "detail": "A 的收货地址", "isDefault": True
}, token=token_a)
address_a = data_of(status, payload)["addrId"]
runner.check(status == 200, "buyer A creates an address", payload)
status, payload = call("POST", "/api/addresses", {
    "receiver": "安全测试B", "phone": "13900002222", "detail": "B 的收货地址", "isDefault": True
}, token=token_b)
address_b = data_of(status, payload)["addrId"]
runner.check(status == 200, "buyer B creates an address", payload)
status, payload = call("PUT", f"/api/addresses/{address_a}", {
    "receiver": "attacker", "phone": "13900002222", "detail": "hacked", "isDefault": True
}, token=token_b)
runner.check(status == 404, "buyer B cannot edit buyer A's address", payload)
status, payload = call("PUT", f"/api/addresses/{address_a}/default", token=token_b)
runner.check(status == 404, "buyer B cannot set buyer A's default address", payload)
status, payload = call("DELETE", f"/api/addresses/{address_a}", token=token_b)
runner.check(status == 404, "buyer B cannot delete buyer A's address", payload)
status, payload = call("GET", "/api/addresses", token=token_a)
addresses_a = data_of(status, payload)
runner.check(
    status == 200 and len(addresses_a) == 1 and addresses_a[0]["receiver"] == "安全测试A",
    "buyer A's address is unchanged after cross-user attempts",
    payload,
)

runner.section("cart and order ownership")
status, payload = call("POST", "/api/cart/items", {"skuId": 1, "quantity": 1}, token=token_a)
cart_a = data_of(status, payload)[0]["cartId"]
runner.check(status == 200, "buyer A adds a cart item", payload)
status, payload = call("PUT", f"/api/cart/items/{cart_a}", {"quantity": 2}, token=token_b)
runner.check(status == 404, "buyer B cannot modify buyer A's cart", payload)
status, payload = call("DELETE", f"/api/cart/items/{cart_a}", token=token_b)
runner.check(status == 404, "buyer B cannot delete buyer A's cart item", payload)
status, payload = call("GET", "/api/cart", token=token_a)
runner.check(status == 200 and data_of(status, payload)[0]["quantity"] == 1,
             "buyer A's cart is unchanged after cross-user attempts", payload)
status, payload = call("POST", "/api/orders", {
    "addressId": address_a, "ucId": None, "items": [{"skuId": 1, "quantity": 1}]
}, token=token_b)
runner.check(status == 400, "buyer B cannot order with buyer A's address", payload)
status, payload = call("POST", "/api/orders", {
    "addressId": address_a, "ucId": None, "items": [{"skuId": 1, "quantity": 1}]
}, token=token_a)
order_a = data_of(status, payload)["orderId"]
runner.check(status == 200, "buyer A places an order", payload)
status, payload = call("GET", f"/api/orders/{order_a}", token=token_b)
runner.check(status == 404, "buyer B cannot read buyer A's order", payload)
status, payload = call("POST", f"/api/orders/{order_a}/pay", {"payMethod": 1}, token=token_b)
runner.check(status == 403, "buyer B cannot pay buyer A's order", payload)
status, payload = call("POST", f"/api/orders/{order_a}/cancel", token=token_b)
runner.check(status == 403, "buyer B cannot cancel buyer A's order", payload)
status, payload = call("POST", f"/api/orders/{order_a}/confirm", token=token_b)
runner.check(status == 403, "buyer B cannot confirm buyer A's order", payload)
status, payload = call("POST", f"/api/orders/{order_a}/reviews", {"skuId": 1, "rating": 5}, token=token_b)
runner.check(status == 403, "buyer B cannot review buyer A's order", payload)
status, payload = call("GET", f"/api/orders/{order_a}", token=token_a)
runner.check(
    status == 200 and data_of(status, payload)["status"] == 1
    and data_of(status, payload)["payment"] is None,
    "buyer A's order is unchanged after cross-user attempts",
    payload,
)

runner.section("coupon ownership")
status, payload = call("POST", "/api/coupons/1/claim", token=token_a)
uc_a = data_of(status, payload)["ucId"]
runner.check(status == 200, "buyer A claims coupon 1", payload)
status, payload = call("POST", "/api/orders", {
    "addressId": address_b, "ucId": uc_a, "items": [{"skuId": 1, "quantity": 1}]
}, token=token_b)
runner.check(status == 400, "buyer B cannot use buyer A's coupon", payload)
status, payload = call("GET", "/api/orders", token=token_b)
runner.check(
    status == 200 and all(item["orderId"] != order_a for item in data_of(status, payload)["content"]),
    "buyer B's order list does not expose buyer A's order",
    payload,
)

runner.section("admin scope and missing admin endpoints")
status, payload = call("GET", "/api/admin/users", token=admin_token)
runner.check(status == 404, "there is no user-management admin endpoint", payload)
status, payload = call("POST", "/api/admin/orders/1/cancel", token=admin_token)
runner.check(status == 404, "there is no admin refund endpoint", payload)

runner.section("upload validation")
valid_png = SEED_PNG.read_bytes()
status, payload = call("GET", "/api/admin/products/1/images", token=admin_token)
image_count_before = len(data_of(status, payload))
runner.check(status == 200 and image_count_before == 2, "seed product starts with two images", payload)

status, payload, _, _ = multipart_upload(1, token_a, "buyer.png", valid_png)
runner.check(status == 403, "buyer cannot upload product images", payload)

status, payload, _, _ = multipart_upload(1, admin_token, "shell.txt", b"plain text", content_type="text/plain")
runner.check(status == 400, "unsupported extension is rejected", payload)
status, payload, _, _ = multipart_upload(1, admin_token, "fake.png", b"not an image", content_type="image/png")
runner.check(status == 400, "file with invalid magic bytes is rejected", payload)
status, payload, _, _ = multipart_upload(1, admin_token, "mismatch.jpg", valid_png, content_type="image/jpeg")
runner.check(status == 400, "extension/content mismatch is rejected", payload)
status, payload, _, _ = multipart_upload(1, admin_token, "missing.png", b"", include_file=False)
runner.check(status in (400, 413), "multipart upload without a file is rejected with a business error", payload)
status, payload, _, _ = multipart_upload(
    1, admin_token, "too-big.png", b"\x89PNG\r\n\x1a\n" + b"\x00" * (5 * 1024 * 1024 + 64),
    content_type="image/png",
)
runner.check(
    status in (400, 413) and isinstance(payload, dict) and payload.get("success") is False,
    "oversize upload is rejected with a JSON error",
    payload,
)
status, payload = call("GET", "/api/admin/products/1/images", token=admin_token)
runner.check(
    status == 200 and len(data_of(status, payload)) == image_count_before,
    "invalid uploads do not create image records",
    payload,
)

status, payload, _, _ = multipart_upload(1, admin_token, "../../evil.png", valid_png)
image_url = data_of(status, payload)["imageUrl"] if status == 200 else None
runner.check(
    status == 200 and re.fullmatch(r"/uploads/products/[0-9a-f]{32}\.png", image_url or "") is not None,
    "traversal-style upload filename is replaced by a generated UUID name",
    payload,
)
if status == 200:
    traversal_image_id = data_of(status, payload)["imageId"]
    status, payload = call("DELETE", f"/api/admin/products/1/images/{traversal_image_id}", token=admin_token)
    runner.check(status == 200 and len(data_of(status, payload)) == 2, "cleanup traversal upload", payload)

uploaded_ids = []
for index in range(3):
    status, payload, _, _ = multipart_upload(1, admin_token, f"limit-{index}.png", valid_png)
    if status == 200:
        uploaded_ids.append(data_of(status, payload)["imageId"])
runner.check(len(uploaded_ids) == 3, "three more images can be uploaded to reach five", uploaded_ids)
status, payload, _, _ = multipart_upload(1, admin_token, "limit-4.png", valid_png)
runner.check(status == 409, "a sixth image is rejected", payload)
status, payload = call("GET", "/api/admin/products/1/images", token=admin_token)
runner.check(status == 200 and len(data_of(status, payload)) == 5, "product image count stays at five", payload)
for image_id in uploaded_ids:
    status, payload = call("DELETE", f"/api/admin/products/1/images/{image_id}", token=admin_token)
    if status != 200:
        runner.check(False, f"cleanup uploaded image {image_id}", payload)
status, payload = call("GET", "/api/admin/products/1/images", token=admin_token)
runner.check(
    status == 200 and len(data_of(status, payload)) == image_count_before,
    "uploaded images are removed after the test",
    payload,
)

sys.exit(runner.finish())
