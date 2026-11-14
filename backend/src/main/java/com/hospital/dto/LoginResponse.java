package com.hospital.dto;

import com.hospital.domain.enums.Role;
import lombok.Data;

/**
 * 登录响应：令牌 + 用户信息（前端据此渲染角色菜单）。
 */
@Data
public class LoginResponse {

    private String token;
    private Long userId;
    private String username;
    private String name;
    private Role role;
    /** 医生角色关联的 doctorId，其余角色为 null */
    private Long doctorId;
}
