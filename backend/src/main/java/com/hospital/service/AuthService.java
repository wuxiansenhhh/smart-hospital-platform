package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.User;
import com.hospital.dto.LoginResponse;
import com.hospital.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 认证服务：登录签发令牌，令牌 → 用户绑定（内存存储）。
 *
 * <p>Phase 3 简化：令牌存于内存 ConcurrentHashMap，重启后失效；细粒度 RBAC 与 JWT/Redis 待 Phase 4。</p>
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;

    /** token -> userId */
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
        String token = UUID.randomUUID().toString().replace("-", "");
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

    /** 校验令牌，返回用户；无效抛 401。 */
    public User validate(String token) {
        if (token == null || token.isEmpty()) {
            throw new BusinessException(401, "未登录");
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
