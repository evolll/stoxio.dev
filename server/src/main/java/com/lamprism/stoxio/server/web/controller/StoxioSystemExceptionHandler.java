/*
 * Copyright (C) 2024-2026 Lamprism
 *
 * Global exception handler. Translates uncaught failures into the unified response envelope.
 */

package com.lamprism.stoxio.server.web.controller;

import com.lamprism.stoxio.common.StoxioErrorCode;
import com.lamprism.stoxio.common.http.HttpResponse;
import com.lamprism.stoxio.market.MarketErrorCode;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeanInstantiationException;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import tech.rollw.common.web.CommonErrorCode;
import tech.rollw.common.web.CommonRuntimeException;
import tech.rollw.common.web.ErrorCode;
import tech.rollw.common.web.ErrorCodeFinder;
import tech.rollw.common.web.UserErrorCode;
import tech.rollw.common.web.WebCommonErrorCode;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Global exception handler.
 * Maps exceptions to the unified {@link HttpResponse} envelope with proper error codes
 * and localized messages via {@link MessageSource}.
 *
 * @author RollW
 */
@ControllerAdvice
@RestController
public class StoxioSystemExceptionHandler {
    private static final Logger logger = LoggerFactory.getLogger(StoxioSystemExceptionHandler.class);

    private final ErrorCodeFinder errorCodeFinder;
    private final MessageSource messageSource;

    public StoxioSystemExceptionHandler(ErrorCodeFinder errorCodeFinder,
                                        MessageSource messageSource) {
        this.errorCodeFinder = errorCodeFinder;
        this.messageSource = messageSource;
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<HttpResponse<Void>> handleNoHandlerFoundException(
            NoHandlerFoundException e, HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return ResponseEntity.ok().build();
        }
        return buildResponse(CommonErrorCode.ERROR_NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<HttpResponse<Void>> handleMethodNotSupportedException() {
        return buildResponse(WebCommonErrorCode.ERROR_METHOD_NOT_ALLOWED, null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<HttpResponse<Void>> handleHttpMessageNotReadableException(HttpMessageNotReadableException e) {
        return buildResponse(WebCommonErrorCode.ERROR_BODY_MISSING, null);
    }

    @ExceptionHandler(HttpMessageNotWritableException.class)
    public ResponseEntity<HttpResponse<Void>> handleHttpMessageNotWritableException(HttpMessageNotWritableException e) {
        // A broken pipe / client abort here means the client closed the connection while we
        // were still writing the response (e.g. page navigation cancelling a polling request).
        // The socket is already dead, so there is nothing to write back; log at debug only.
        if (isClientAbort(e)) {
            logger.debug("Client disconnected before response was fully written: {}", e.getMessage());
            return null;
        }
        logger.error("Failed to serialize response: {}", e.getMessage(), e);
        return buildResponse(CommonErrorCode.ERROR_INTERNAL, e.getMessage());
    }

    @ExceptionHandler(ErrorResponseException.class)
    public ResponseEntity<HttpResponse<Void>> handleErrorResponseException(ErrorResponseException e) {
        ErrorCode errorCode = errorCodeForStatus(e.getStatusCode());
        return buildResponse(e.getStatusCode(), errorCode, resolveErrorResponseMessage(e));
    }

    @ExceptionHandler({BindException.class, ConstraintViolationException.class, ValidationException.class})
    public ResponseEntity<HttpResponse<Void>> handleParamException(Exception e) {
        return buildResponse(WebCommonErrorCode.ERROR_PARAM_FAILED, e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<HttpResponse<Void>> handleMethodArgumentNotValidException(
            MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .reduce((s1, s2) -> s1 + "; " + s2)
                .orElse(e.getMessage());
        return buildResponse(WebCommonErrorCode.ERROR_PARAM_FAILED, message);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<HttpResponse<Void>> handleIllegalArgumentException(IllegalArgumentException e) {
        return buildResponse(WebCommonErrorCode.ERROR_HTTP_REQUEST, e.getMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<HttpResponse<Void>> handleMethodTypeMismatchException(
            MethodArgumentTypeMismatchException e) {
        return buildResponse(WebCommonErrorCode.ERROR_PARAM_FAILED, e.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<HttpResponse<Void>> handleAccessDeniedException() {
        return buildResponse(StoxioErrorCode.ERROR_BAD_CREDENTIALS, null);
    }

    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<HttpResponse<Void>> handleDisabledException() {
        return buildResponse(UserErrorCode.ERROR_USER_DISABLED, null);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<HttpResponse<Void>> handleAuthenticationException(AuthenticationException e) {
        if (e instanceof InsufficientAuthenticationException) {
            return buildResponse(StoxioErrorCode.ERROR_TOKEN_INVALID, null);
        }
        logger.warn("Auth error: {}, type: {}", e.getMessage(), e.getClass().getCanonicalName());
        return buildResponse(StoxioErrorCode.ERROR_TOKEN_INVALID, null);
    }

    @ExceptionHandler(CommonRuntimeException.class)
    public ResponseEntity<HttpResponse<Void>> handleCommonRuntimeException(
            CommonRuntimeException e, HttpServletRequest request) {
        if (logger.isTraceEnabled()) {
            logger.trace("Common runtime exception: {}", e.getMessage(), e);
        }
        ErrorCode errorCode = errorCodeFinder.fromThrowable(e);
        String message = tryGetMessage(e, request);
        return buildResponse(errorCode, message);
    }

    @ExceptionHandler(NullPointerException.class)
    public ResponseEntity<HttpResponse<Void>> handleNullPointerException(NullPointerException e) {
        logger.error("Null pointer exception: {}", e.getMessage(), e);
        return buildResponse(CommonErrorCode.ERROR_NULL, e.getMessage());
    }

    @ExceptionHandler(FileNotFoundException.class)
    public ResponseEntity<HttpResponse<Void>> handleFileNotFoundException(FileNotFoundException e) {
        return buildResponse(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, e.getMessage());
    }

    @ExceptionHandler(IOException.class)
    public ResponseEntity<HttpResponse<Void>> handleIOException(IOException e) {
        // Broken pipe / connection reset: the client closed the connection. Nothing to write back.
        if (isClientAbort(e)) {
            logger.debug("Client disconnected during IO: {}", e.getMessage());
            return null;
        }
        logger.warn("IO error: {}", e.toString(), e);
        return buildResponse(CommonErrorCode.ERROR_INTERNAL, e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<HttpResponse<Void>> handleException(Exception e) throws Throwable {
        if (e instanceof ServletException se && se.getRootCause() != null) {
            throw se.getRootCause();
        }
        if (e instanceof BeanInstantiationException) {
            throw e;
        }
        if (isClientAbort(e)) {
            logger.debug("Client disconnected: {}", e.getMessage());
            return null;
        }
        logger.error("Unhandled exception: {}", e.getMessage(), e);
        ErrorCode errorCode = errorCodeFinder.fromThrowable(e);
        return buildResponse(errorCode, e.getMessage());
    }

    /**
     * Detects whether a throwable was caused by the client closing the connection
     * (broken pipe, connection reset). These are not server faults: the socket is
     * already gone, so we must not try to write a response and should not log as ERROR.
     */
    public static boolean isClientAbort(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            String className = cause.getClass().getName();
            if (className.endsWith("ClientAbortException")) {
                return true;
            }
            String message = cause.getMessage();
            if (message != null) {
                String lower = message.toLowerCase(Locale.ROOT);
                if (lower.contains("broken pipe")
                        || lower.contains("connection reset")
                        || lower.contains("connection reset by peer")
                        || lower.contains("an established connection was aborted")) {
                    return true;
                }
            }
            if (cause == cause.getCause()) {
                break;
            }
        }
        return false;
    }

    private ResponseEntity<HttpResponse<Void>> buildResponse(ErrorCode errorCode, String message) {
        HttpStatus status = HttpStatus.resolve(errorCode.getStatus());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        return buildResponse(status, errorCode, message);
    }

    private ResponseEntity<HttpResponse<Void>> buildResponse(HttpStatusCode status,
                                                             ErrorCode errorCode,
                                                             String message) {
        // When the response content type is text/event-stream (SSE endpoint),
        // we cannot write a JSON HttpResponse because no converter exists for that combo.
        // Write the error as an SSE comment directly, matching the controller's error protocol.
        if (isSseResponse()) {
            writeSseError(errorCode, message);
            return null;
        }

        String resolvedMessage = message != null ? message : errorCode.getName();
        HttpResponse<Void> body = HttpResponse.of(errorCode, resolvedMessage);
        return ResponseEntity.status(status.value()).body(body);
    }

    private ErrorCode errorCodeForStatus(HttpStatusCode status) {
        int value = status.value();
        if (value == HttpStatus.NOT_FOUND.value()) {
            return CommonErrorCode.ERROR_NOT_FOUND;
        }
        if (value == HttpStatus.METHOD_NOT_ALLOWED.value()) {
            return WebCommonErrorCode.ERROR_METHOD_NOT_ALLOWED;
        }
        if (value >= HttpStatus.BAD_REQUEST.value() && value < HttpStatus.INTERNAL_SERVER_ERROR.value()) {
            return WebCommonErrorCode.ERROR_HTTP_REQUEST;
        }
        return CommonErrorCode.ERROR_INTERNAL;
    }

    private String resolveErrorResponseMessage(ErrorResponseException e) {
        String detail = e.getBody().getDetail();
        if (detail != null && !detail.isBlank()) {
            return detail;
        }
        return e.getMessage();
    }

    /**
     * Checks if the current response is an SSE (text/event-stream) response.
     * When the exception occurs before the handler method is reached (e.g. in security filters),
     * the response content type may not be set yet, so we also check the request's Accept header.
     */
    private boolean isSseResponse() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return false;
        }
        String contentType = attrs.getResponse().getContentType();
        if (contentType != null && contentType.contains(MediaType.TEXT_EVENT_STREAM_VALUE)) {
            return true;
        }
        String accept = attrs.getRequest().getHeader("Accept");
        return accept != null && accept.contains(MediaType.TEXT_EVENT_STREAM_VALUE);
    }

    /**
     * Writes an SSE-formatted error directly to the response, matching the
     * {@code :error=<message>} protocol used by {@code AdvisorController}.
     */
    private void writeSseError(ErrorCode errorCode, String message) {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return;
        }
        HttpServletResponse response = attrs.getResponse();
        if (response == null || response.isCommitted()) {
            return;
        }
        String errorMessage = message != null ? message : errorCode.getName();
        try {
            response.getOutputStream().write(
                    (":" + "error=" + errorMessage + "\n\n").getBytes(StandardCharsets.UTF_8));
            response.getOutputStream().flush();
            response.setStatus(HttpStatus.OK.value());
        } catch (IOException e) {
            logger.debug("Failed to write SSE error response", e);
        }
    }

    private String tryGetMessage(CommonRuntimeException e, HttpServletRequest request) {
        if (e.getMessage() == null || e.getMessage().isEmpty()) {
            return null;
        }
        Locale locale = resolveLocale(request);
        try {
            return messageSource.getMessage(e.getMessage(), e.getArgs(), locale);
        } catch (Exception ignored) {
            return tryFormatMessage(e.getMessage(), e.getArgs());
        }
    }

    private String tryFormatMessage(String message, Object[] args) {
        if (args == null || args.length == 0) {
            return message;
        }
        try {
            return MessageFormat.format(message, args);
        } catch (Exception e) {
            return message;
        }
    }

    private Locale resolveLocale(HttpServletRequest request) {
        String header = request.getHeader("Accept-Language");
        if (header == null || header.isBlank()) {
            return Locale.ENGLISH;
        }
        String first = header.split(",")[0].trim().split(";")[0].trim();
        return Locale.forLanguageTag(first);
    }

    // -- Error record system --

    private final Deque<ErrorRecord> errorRecords = new ArrayDeque<>();

    public record ErrorRecord(ErrorCode errorCode, String message, long timestamp) {
    }

    private void recordError(ErrorCode errorCode, Throwable throwable) {
        synchronized (errorRecords) {
            if (errorRecords.size() >= 100) {
                errorRecords.removeFirst();
            }
            errorRecords.addLast(new ErrorRecord(errorCode, throwable.getMessage(), System.currentTimeMillis()));
        }
    }

    @GetMapping("/api/v1/admin/system/errors")
    public List<ErrorRecord> getErrorRecords() {
        synchronized (errorRecords) {
            return List.copyOf(errorRecords);
        }
    }
}
