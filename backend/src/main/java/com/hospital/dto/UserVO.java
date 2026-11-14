package com.hospital.dto;

import com.hospital.domain.enums.Role;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户管理视图对象（不暴露密码哈希）。
 */
@Data
public class UserVO {

    private Long id;
    private String username;
    private String name;
    private Role role;
    private Long doctorId;
    private Integer status;
    private LocalDateTime createdAt;

    public static UserVO from(com.hospital.domain.User u) {
        UserVO vo = new UserVO();
        vo.setId(u.getId());
        vo.setUsername(u.getUsername());
        vo.setName(u.getName());
        vo.setRole(u.getRole());
        vo.setDoctorId(u.getDoctorId());
        vo.setStatus(u.getStatus());
        vo.setCreatedAt(u.getCreatedAt());
        return vo;
    }
}
