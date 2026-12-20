package com.hmall.user.security;

import com.hmall.common.domain.R;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * @PreAuthorize 校验失败发生在 Controller 方法内，会被 MVC 的异常解析器捕获，
 * 这里显式转成 403，避免落到 CommonExceptionAdvice 的通用 500 处理。
 */
@RestControllerAdvice
public class MethodSecurityExceptionAdvice {

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<R<Void>> handleAccessDenied(AccessDeniedException e) {
        return ResponseEntity.status(403).body(R.error(403, "无访问权限"));
    }
}
