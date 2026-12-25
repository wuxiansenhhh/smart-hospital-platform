package com.hospital.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Locale;

/**
 * 全局异常处理：统一转换为 ApiResponse。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException e) {
        log.warn("业务异常: code={}, msg={}", e.getCode(), e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error(e.getCode(), e.getMessage()));
    }

    /**
     * 资源冲突单独映射 409：床位被占用、状态不允许、重复操作、并发抢锁失败。
     * 仅 {@link BusinessConflictException} 走该分支，其他 BusinessException 仍为 400。
     */
    @ExceptionHandler(BusinessConflictException.class)
    public ResponseEntity<ApiResponse<Void>> handleConflict(BusinessConflictException e) {
        log.warn("业务冲突: code={}, msg={}", e.getCode(), e.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error(e.getCode(), e.getMessage()));
    }

    /**
     * 数据库悲观锁超时：属于临时基础设施故障，映射 503，不冒充业务冲突。
     */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ApiResponse<Void>> handleLockTimeout(PessimisticLockingFailureException e) {
        log.warn("资源锁竞争超时: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.error(503, "资源繁忙，请稍后重试"));
    }

    /**
     * 数据库完整性异常：只有「留观 active_bed_id / active_visit_id 唯一约束」这一
     * 已确认的资源并发竞争才映射 409；其余完整性异常仍为 500。
     *
     * <p>该处理器在事务代理已完成回滚之后才被调用，不会在 rollback-only 事务内吞异常。</p>
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrity(DataIntegrityViolationException e) {
        if (isActiveObservationConflict(e)) {
            log.warn("留观占位唯一约束冲突: {}", e.getMostSpecificCause().getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(409, "床位或就诊已被占用"));
        }
        log.error("数据库完整性异常", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error(500, "数据完整性异常"));
    }

    private boolean isActiveObservationConflict(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            String message = t.getMessage();
            if (message == null) {
                continue;
            }
            String upper = message.toUpperCase(Locale.ROOT);
            boolean mentionsActive = upper.contains("UK_OBS_ACTIVE_BED")
                    || upper.contains("UK_OBS_ACTIVE_VISIT")
                    || upper.contains("ACTIVE_BED_ID")
                    || upper.contains("ACTIVE_VISIT_ID");
            boolean uniqueViolation = upper.contains("UNIQUE")
                    || upper.contains("DUPLICATE KEY")
                    || upper.contains("UK_OBS_ACTIVE");
            if (mentionsActive && uniqueViolation) {
                return true;
            }
        }
        return false;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException e) {
        FieldError fe = e.getBindingResult().getFieldError();
        String msg = fe != null ? fe.getField() + ": " + fe.getDefaultMessage() : "参数校验失败";
        log.warn("参数校验失败: {}", msg);
        return ResponseEntity.badRequest().body(ApiResponse.error(400, msg));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleOther(Exception e) {
        log.error("系统异常", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error(500, "系统异常: " + e.getMessage()));
    }
}
