package com.hmall.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmall.common.domain.R;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 把 Spring Security 过滤器链里的 401/403 统一写成项目约定的 R 结构
 */
public final class SecurityErrorWriter {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SecurityErrorWriter() {
    }

    public static void write(HttpServletResponse response, int code, String msg) throws IOException {
        response.setStatus(code);
        response.setContentType("application/json;charset=UTF-8");
        MAPPER.writeValue(response.getWriter(), R.error(code, msg));
    }
}
