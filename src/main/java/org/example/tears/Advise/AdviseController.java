package org.example.tears.Advise;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.example.tears.Api.ApiException;
import org.example.tears.Api.ApiLanguage;
import org.example.tears.Api.ApiMessage;
import org.example.tears.Api.ApiMessageCatalog;
import org.example.tears.Api.ApiResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * معالجة موحدة للأخطاء: نفس شكل الاستجابة (success=false, message) مع messageKey و messageAr و messageEn.
 * لا تُكشف تفاصيل تقنية أو Stack Trace للمستخدم؛ تُسجل في السجل فقط.
 */
@Slf4j
@ControllerAdvice
public class AdviseController {

    // ================= CUSTOM EXCEPTION =================
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse> handleApiException(ApiException e) {

        return ResponseEntity.status(e.getStatus())
                .body(new ApiResponse(false, e.getMessage()));
    }

    // ================= VALIDATION (@Valid على Body) =================
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationErrors(MethodArgumentNotValidException ex,
                                                                      HttpServletRequest request) {
        List<Map<String, Object>> details = new ArrayList<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            details.add(fieldDetail(error.getField(), error.getDefaultMessage(), error.getCode()));
        }
        ex.getBindingResult().getGlobalErrors().forEach(error ->
                details.add(fieldDetail(error.getObjectName(), error.getDefaultMessage(), error.getCode())));
        return validationResponse(details, ApiLanguage.isEnglish(request));
    }

    // ================= VALIDATION (@Validated على المعاملات) =================
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraint(ConstraintViolationException e,
                                                                HttpServletRequest request) {
        List<Map<String, Object>> details = new ArrayList<>();
        for (ConstraintViolation<?> violation : e.getConstraintViolations()) {
            String path = String.valueOf(violation.getPropertyPath());
            String field = path.contains(".") ? path.substring(path.lastIndexOf('.') + 1) : path;
            details.add(fieldDetail(field, violation.getMessage(),
                    violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName()));
        }
        return validationResponse(details, ApiLanguage.isEnglish(request));
    }

    // ================= طلب غير صحيح =================
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return keyed(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER_TYPE", e.getName());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse> handleUnreadable(HttpMessageNotReadableException e) {
        log.debug("Unreadable request body: {}", e.getMessage());
        return keyed(HttpStatus.BAD_REQUEST, "INVALID_REQUEST_BODY");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse> handleMissingParameter(MissingServletRequestParameterException e) {
        return keyed(HttpStatus.BAD_REQUEST, "MISSING_PARAMETER", e.getParameterName());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiResponse> handleMissingPart(MissingServletRequestPartException e) {
        return keyed(HttpStatus.BAD_REQUEST, "MISSING_PARAMETER", e.getRequestPartName());
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiResponse> handleMissingHeader(MissingRequestHeaderException e) {
        return keyed(HttpStatus.BAD_REQUEST, "MISSING_HEADER", e.getHeaderName());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return keyed(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse> handleMediaType(HttpMediaTypeNotSupportedException e) {
        return keyed(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse> handleUploadSize(MaxUploadSizeExceededException e) {
        return keyed(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE");
    }

    // ================= NOT FOUND =================
    @ExceptionHandler({
            NoHandlerFoundException.class,
            NoResourceFoundException.class
    })
    public ResponseEntity<ApiResponse> handleNotFound(Exception e) {
        return keyed(HttpStatus.NOT_FOUND, "ENDPOINT_NOT_FOUND");
    }

    // ================= ILLEGAL ARGUMENT =================
    // رسالة أعمال معروفة تظهر كما هي؛ أي رسالة تقنية (مثل No enum constant ...) لا تُكشف
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse> handleIllegalArgument(IllegalArgumentException e) {
        if (ApiMessageCatalog.isKnown(e.getMessage())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ApiResponse(false, e.getMessage()));
        }
        log.warn("Illegal argument: {}", e.getMessage());
        return keyed(HttpStatus.BAD_REQUEST, "INVALID_DATA");
    }

    // ================= DATA =================
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse> handleDataIntegrity(DataIntegrityViolationException e) {
        log.warn("Data integrity violation", e);
        return keyed(HttpStatus.CONFLICT, "DATA_CONFLICT");
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, PessimisticLockingFailureException.class})
    public ResponseEntity<ApiResponse> handleLocking(Exception e) {
        log.warn("Concurrent update", e);
        return keyed(HttpStatus.CONFLICT, "CONCURRENT_UPDATE");
    }

    // ================= SECURITY =================
    // رفض @PreAuthorize داخل المتحكم: 403 بدل أن يلتقطه معالج Exception العام فيعيد 500
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse> handleAccessDenied(AccessDeniedException e) {
        return keyed(HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse> handleAuthentication(AuthenticationException e) {
        return keyed(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
    }

    // ================= GENERAL ERROR =================
    // يُسجل الخطأ كاملًا في السجل، وتعود للمستخدم رسالة عامة بدون تفاصيل تقنية
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse> handleGeneral(Exception e) {
        log.error("Unhandled exception", e);
        return keyed(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR");
    }

    // =====================================================

    private static ResponseEntity<ApiResponse> keyed(HttpStatus status, String key, Object... args) {
        return ResponseEntity.status(status).body(ApiResponse.ofKey(false, key, args));
    }

    private static Map<String, Object> fieldDetail(String field, String defaultMessage, String code) {
        ApiMessage resolved = ApiMessageCatalog.isKnown(defaultMessage)
                ? ApiMessageCatalog.resolve(defaultMessage)
                : ApiMessageCatalog.byKey(genericKey(code));
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("field", field);
        detail.put("messageKey", resolved.key());
        detail.put("messageAr", resolved.ar());
        detail.put("messageEn", resolved.en());
        return detail;
    }

    /** رسائل Bean Validation الافتراضية (بدون message=) تتحول لرسالة عامة مترجمة. */
    private static String genericKey(String code) {
        if (code == null) {
            return "FIELD_INVALID";
        }
        return switch (code) {
            case "NotNull", "NotBlank", "NotEmpty" -> "FIELD_REQUIRED";
            default -> "FIELD_INVALID";
        };
    }

    private static ResponseEntity<Map<String, Object>> validationResponse(List<Map<String, Object>> details,
                                                                          boolean english) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (Map<String, Object> detail : details) {
            String text = (String) (english ? detail.get("messageEn") : detail.get("messageAr"));
            if (text == null) {
                text = (String) (english ? detail.get("messageAr") : detail.get("messageEn"));
            }
            detail.put("message", text);
            errors.putIfAbsent((String) detail.get("field"), text);
        }
        ApiMessage summary = ApiMessageCatalog.byKey("VALIDATION_ERROR");
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", false);
        response.put("message", summary.text(english));
        response.put("messageKey", summary.key());
        response.put("messageAr", summary.ar());
        response.put("messageEn", summary.en());
        response.put("errors", errors);
        response.put("fieldErrors", details);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }
}
