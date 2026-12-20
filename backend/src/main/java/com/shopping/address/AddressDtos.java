package com.shopping.address;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AddressDtos {

    private AddressDtos() {
    }

    public record AddressResponse(
            int addrId,
            String receiver,
            String phone,
            String detail,
            boolean isDefault
    ) {
    }

    public record AddressRequest(
            @NotBlank(message = "收货人不能为空")
            @Size(max = 50, message = "收货人长度不能超过 50 个字符")
            String receiver,

            @NotBlank(message = "联系电话不能为空")
            @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
            String phone,

            @NotBlank(message = "详细地址不能为空")
            @Size(max = 200, message = "详细地址长度不能超过 200 个字符")
            String detail,

            boolean isDefault
    ) {
    }
}

