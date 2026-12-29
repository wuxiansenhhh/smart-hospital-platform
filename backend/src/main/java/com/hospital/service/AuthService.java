package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.User;
import com.hospital.dto.LoginResponse;
import com.hospital.repository.UserRepository;
import com.hospital.security.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 认证服务：登录签发 JWT 令牌，令牌 → 用户绑定。
 *
 * <p>Phase 4 升级：使用 JWT（无状态，重启不失效）；同时保留内存 token 兜底兼容旧前端。</p>
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final JwtTokenProvider jwtTokenProvider;

    /** token -> userId（兼容旧内存模式；JWT 模式不依赖此存储） */
    private final Map<String, Long> tokenStore = new ConcurrentHashMap<>();

    public LoginResponse login(String username, String password) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BusinessException(401, "用户名或密码错误"));
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(403, "账号已停用");
        }
        if (!verifyPassword(password, user.getPasswordHash())) {
            throw new BusinessException(401, "用户名或密码错误");
        }
        // 签发 JWT
        String roleStr = user.getRole() != null ? user.getRole().name() : "";
        String token = jwtTokenProvider.generateToken(user.getId(), user.getUsername(), roleStr);
        // 兼容：同时写入内存（用于登出黑名单扩展）
        tokenStore.put(token, user.getId());

        LoginResponse resp = new LoginResponse();
        resp.setToken(token);
        resp.setUserId(user.getId());
        resp.setUsername(user.getUsername());
        resp.setName(user.getName());
        resp.setRole(user.getRole());
        resp.setDoctorId(user.getDoctorId());
        return resp;
    }

    /** 校验令牌，返回用户；无效抛 401。优先按 JWT 解析，失败回退内存 token。 */
    public User validate(String token) {
        if (token == null || token.isEmpty()) {
            throw new BusinessException(401, "未登录");
        }
        // 1. 尝试 JWT 解析
        try {
            Claims claims = jwtTokenProvider.parseToken(token);
            Long userId = claims.get("uid", Long.class);
            if (userId != null) {
                return userRepository.findById(userId)
                        .orElseThrow(() -> new BusinessException(401, "用户不存在"));
            }
        } catch (JwtException ignored) {
            // 2. 回退内存 token（兼容旧会话）
        }
        Long userId = tokenStore.get(token);
        if (userId == null) {
            throw new BusinessException(401, "令牌已失效，请重新登录");
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(401, "用户不存在"));
    }

    public void logout(String token) {
        if (token != null) {
            tokenStore.remove(token);
        }
    }

    /** SHA-256(salt + password) hex。 */
    static String hashPassword(String password, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest((salt + password).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private boolean verifyPassword(String password, String stored) {
        int idx = stored.indexOf(':');
        if (idx <= 0) {
            return false;
        }
        String salt = stored.substring(0, idx);
        String hash = stored.substring(idx + 1);
        return hashPassword(password, salt).equals(hash);
    }
}
