package com.rentwear.common;

import org.springframework.boot.jackson.JacksonComponent;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.jdk.StringDeserializer;

/**
 * Chuỗi có ký tự 0 trong body JSON bị từ chối (400): PostgreSQL không lưu được. Không lặng lẽ bỏ ký tự, vì khi đó mật
 * khẩu hay nội dung sẽ khác thứ người dùng gửi. Thông báo lỗi không kèm chuỗi, vì có thể là mật khẩu.
 */
@JacksonComponent
public class NullCharacterRejectingDeserializer extends StringDeserializer {
    @Override
    public String deserialize(JsonParser p, DeserializationContext ctxt) {
        String value = super.deserialize(p, ctxt);
        if (value != null && value.indexOf('\0') >= 0) {
            ctxt.reportInputMismatch(this, "Null character in string");
        }
        return value;
    }
}
