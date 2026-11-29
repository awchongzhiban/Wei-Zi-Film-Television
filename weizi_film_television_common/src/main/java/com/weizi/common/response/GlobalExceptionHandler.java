package com.weizi.common.response;

import com.weizi.common.constants.HttpStatus;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 全局异常处理。
 *
 * <p><b>原则：</b>
 * <ol>
 *   <li>每一类常见异常都给出<b>明确、可执行的中文提示</b>，避免用户只看到"系统繁忙"而无从下手。</li>
 *   <li>真实异常只落服务端日志，<b>绝不外泄</b>堆栈、SQL、表名、列名、连接串等敏感信息。</li>
 *   <li>HTTP 状态码统一使用业务 SUCCESS（前端按 body.code 判断业务成败），
 *       与既有前端拦截器约定保持一致，避免破坏现有调用方。</li>
 * </ol>
 */
@Slf4j
@ControllerAdvice
public class GlobalExceptionHandler {

    /** @RequestBody + @Validated 校验失败 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<WeiZiResult> handleValidationExceptions(MethodArgumentNotValidException ex) {
        List<String> validationMessages = new ArrayList<>();

        // 从异常中提取验证失败的详细信息并添加到错误响应中
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String errorMessage = error.getDefaultMessage();
            validationMessages.add(errorMessage);
        });

        WeiZiResult result = WeiZiResult.error("数据异常，验证不通过！", validationMessages);
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    /** 登录账号或密码错误：返回清晰提示，避免暴露 "Bad credentials" 等技术信息 */
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<WeiZiResult> handleBadCredentials(BadCredentialsException ex) {
        WeiZiResult result = WeiZiResult.error("账号或密码错误");
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    /**
     * 数据库异常（SQL 语法错误、列不存在、连接异常等）：
     * 真实异常只记录到服务端日志，绝不明文返回给前端，避免泄露表名/列名/SQL 等敏感信息。
     */
    @ExceptionHandler({SQLException.class, DataAccessException.class})
    public ResponseEntity<WeiZiResult> handleDatabaseException(Exception ex) {
        log.error("数据库异常", ex);
        WeiZiResult result = WeiZiResult.error("系统繁忙，请稍后重试");
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    // ==================== 以下为增强覆盖：真实使用中高频出现、但此前会落到"系统繁忙"的场景 ====================

    /**
     * 上传文件超过限制（视频/海报上传时高频触发）。
     * 必须给出明确原因，否则用户只会看到"系统繁忙"而反复重试超大文件。
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<WeiZiResult> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        log.warn("上传文件超过大小限制: {}", ex.getMessage());
        WeiZiResult result = WeiZiResult.error("上传文件过大，请减小文件体积或分片后重试");
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    /** 请求体 JSON 格式错误 / 缺失（前端传空 body、JSON 语法错、字段类型对不上） */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<WeiZiResult> handleNotReadable(HttpMessageNotReadableException ex) {
        log.warn("请求数据格式有误: {}", ex.getMessage());
        WeiZiResult result = WeiZiResult.error("请求数据格式有误，请检查后重试");
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    /** 缺少必填的 query/form 参数，例如 ?movieId= 未传 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<WeiZiResult> handleMissingParam(MissingServletRequestParameterException ex) {
        log.warn("缺少请求参数: {}", ex.getParameterName());
        WeiZiResult result = WeiZiResult.error("缺少必要参数：" + ex.getParameterName());
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    /** 参数类型不匹配，例如 movieId=abc（应为数字） */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<WeiZiResult> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        log.warn("参数类型不匹配: {}={}", ex.getName(), ex.getValue());
        WeiZiResult result = WeiZiResult.error("参数格式不正确：" + ex.getName());
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    /** 请求方式不支持（405），例如用 GET 访问只支持 POST 的接口 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<WeiZiResult> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        log.warn("请求方式不支持: {}", ex.getMethod());
        WeiZiResult result = WeiZiResult.error("请求方式不支持：" + ex.getMethod());
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    /** 接口不存在（404）。需配合 spring.mvc.throw-exception-if-no-handler-found=true 生效 */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<WeiZiResult> handleNoHandler(NoHandlerFoundException ex) {
        log.warn("接口不存在: {} {}", ex.getHttpMethod(), ex.getRequestURL());
        WeiZiResult result = WeiZiResult.error("接口不存在：" + ex.getRequestURL());
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    /** @Validated 标注在方法参数（非 @RequestBody）上时的校验失败 */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<WeiZiResult> handleConstraintViolation(ConstraintViolationException ex) {
        List<String> messages = ex.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.toList());
        WeiZiResult result = WeiZiResult.error("数据异常，验证不通过！", messages);
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    /** 权限不足（403） */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<WeiZiResult> handleAccessDenied(AccessDeniedException ex) {
        log.warn("权限不足: {}", ex.getMessage());
        WeiZiResult result = WeiZiResult.error("权限不足，无法执行该操作");
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    /**
     * 业务主动抛出的参数/状态异常。
     * 这类异常的消息由业务代码编写，本身就是面向用户的中文提示（如"评论不存在"），可以直接透出；
     * 但仍做长度截断与空值兜底，避免误抛 NPE 消息或超长堆栈文本。
     */
    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ResponseEntity<WeiZiResult> handleIllegalArgument(RuntimeException ex) {
        log.warn("业务参数异常: {}", ex.getMessage());
        String msg = ex.getMessage();
        if (msg == null || msg.isBlank()) {
            msg = "操作失败，请检查输入后重试";
        } else if (msg.length() > 100) {
            msg = msg.substring(0, 100) + "...";
        }
        WeiZiResult result = WeiZiResult.error(msg);
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }

    /** 兜底：不直接返回 ex.getMessage()，防止把堆栈/SQL 等敏感信息泄露到前端 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<WeiZiResult> handleException(Exception ex) {
        log.error("系统异常", ex);
        WeiZiResult result = WeiZiResult.error("系统繁忙，请稍后重试");
        return ResponseEntity.status(HttpStatus.SUCCESS).body(result);
    }
}
