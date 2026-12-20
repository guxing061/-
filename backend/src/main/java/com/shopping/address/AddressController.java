package com.shopping.address;

import com.shopping.address.AddressDtos.AddressRequest;
import com.shopping.address.AddressDtos.AddressResponse;
import com.shopping.common.api.ApiResponse;
import com.shopping.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/addresses")
@Tag(name = "收货地址", description = "当前用户的收货地址管理")
@SecurityRequirement(name = "bearerAuth")
public class AddressController {

    private final AddressService addressService;

    public AddressController(AddressService addressService) {
        this.addressService = addressService;
    }

    @GetMapping
    @Operation(summary = "我的地址列表")
    public ApiResponse<List<AddressResponse>> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok("获取成功", addressService.list(user.userId()));
    }

    @PostMapping
    @Operation(summary = "新增收货地址")
    public ApiResponse<AddressResponse> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody AddressRequest request
    ) {
        return ApiResponse.ok("地址已新增", addressService.create(user.userId(), request));
    }

    @PutMapping("/{addressId}")
    @Operation(summary = "编辑收货地址")
    public ApiResponse<AddressResponse> update(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable int addressId,
            @Valid @RequestBody AddressRequest request
    ) {
        return ApiResponse.ok("地址已更新", addressService.update(user.userId(), addressId, request));
    }

    @PutMapping("/{addressId}/default")
    @Operation(summary = "设为默认地址")
    public ApiResponse<AddressResponse> setDefault(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable int addressId
    ) {
        return ApiResponse.ok("默认地址已更新", addressService.setDefault(user.userId(), addressId));
    }

    @DeleteMapping("/{addressId}")
    @Operation(summary = "删除收货地址")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable int addressId
    ) {
        addressService.delete(user.userId(), addressId);
        return ApiResponse.ok("地址已删除", null);
    }
}
