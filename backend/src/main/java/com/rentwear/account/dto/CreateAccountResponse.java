package com.rentwear.account.dto;

/** temporaryPassword chỉ có khi admin để trống mật khẩu; chỉ trả về một lần này. */
public record CreateAccountResponse(AccountDetail account, String temporaryPassword) {
}
