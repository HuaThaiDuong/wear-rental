package com.rentwear.security;

import org.springframework.stereotype.Service;

/** Thu hồi token theo users.token_version (contract Iter3 3.9). */
@Service
public class TokenVersionService {

    /**
     * Tăng token_version: mọi token đang có của user hết hiệu lực. Gọi trong transaction của người gọi khi đổi/đặt lại
     * mật khẩu, đăng xuất mọi thiết bị, khóa, đổi role, cấp mật khẩu tạm.
     */
    public void bump(Long userId) {
        throw new UnsupportedOperationException("D9 bước 3");
    }
}
