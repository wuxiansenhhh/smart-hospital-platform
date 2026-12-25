package com.hospital.phase62;

import com.hospital.common.ApiResponse;
import com.hospital.common.BusinessConflictException;
import com.hospital.common.BusinessException;
import com.hospital.common.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 6.2D 第一批：异常到 HTTP 状态的映射。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("BusinessConflictException → 409，业务码 409")
    void conflictMapsTo409() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleConflict(new BusinessConflictException("床位已被占用"));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(409, response.getBody().getCode());
        assertEquals("床位已被占用", response.getBody().getMessage());
    }

    @Test
    @DisplayName("普通 BusinessException 仍映射 400")
    void businessKeeps400() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleBusiness(new BusinessException("参数不合法"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(400, response.getBody().getCode());
    }

    @Test
    @DisplayName("悲观锁超时 → 503，不冒充业务冲突")
    void lockTimeoutMapsTo503() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleLockTimeout(new CannotAcquireLockException("timeout"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals(503, response.getBody().getCode());
    }

    @Test
    @DisplayName("无关的数据完整性异常不得被误报为 409 或 503")
    void unrelatedIntegrityViolationIsNotConflict() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleDataIntegrity(new DataIntegrityViolationException(
                        "could not execute statement; SQL [insert]; constraint [uk_patient_id_card]"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(500, response.getBody().getCode());
    }

    @Test
    @DisplayName("留观 active 唯一约束冲突 → 409")
    void activeObservationUniqueConflictMapsTo409() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleDataIntegrity(new DataIntegrityViolationException(
                        "could not execute statement; duplicate key value violates unique constraint \"uk_obs_active_bed\""));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals(409, response.getBody().getCode());
    }

    @Test
    @DisplayName("异常处理分派：冲突走 409 分支，普通业务异常走 400 分支，锁超时走 503 分支")
    void dispatchResolvesMostSpecificHandler() {
        ExceptionHandlerMethodResolver resolver = new ExceptionHandlerMethodResolver(GlobalExceptionHandler.class);

        assertEquals("handleConflict", resolver.resolveMethod(new BusinessConflictException("x")).getName());
        assertEquals("handleBusiness", resolver.resolveMethod(new BusinessException("x")).getName());
        assertEquals("handleLockTimeout", resolver.resolveMethod(new CannotAcquireLockException("x")).getName());
        assertEquals("handleDataIntegrity",
                resolver.resolveMethod(new DataIntegrityViolationException("x")).getName());
    }
}
