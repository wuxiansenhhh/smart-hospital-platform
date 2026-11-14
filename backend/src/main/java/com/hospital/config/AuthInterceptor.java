package com.hospital.config;

import com.hospital.domain.User;
import com.hospital.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 认证拦截器：校验 X-Auth-Token，注入当前用户到请求属性（userId / role）。
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    public static final String ATTR_USER_ID = "currentUserId";
    public static final String ATTR_ROLE = "currentRole";

    private final AuthService authService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String token = request.getHeader("X-Auth-Token");
        User user = authService.validate(token);
        request.setAttribute(ATTR_USER_ID, user.getId());
        request.setAttribute(ATTR_ROLE, user.getRole().name());
        return true;
    }
}
