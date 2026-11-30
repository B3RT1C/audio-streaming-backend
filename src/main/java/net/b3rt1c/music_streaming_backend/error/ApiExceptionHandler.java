package net.b3rt1c.music_streaming_backend.error;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import net.b3rt1c.music_streaming_backend.dto.ApiError;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private final String maxFileSize;

    public ApiExceptionHandler(
            @Value("${spring.servlet.multipart.max-file-size:500MB}") String maxFileSize) {
        this.maxFileSize = maxFileSize;
    }

    @ExceptionHandler(RangeNotSatisfiableException.class)
    public ResponseEntity<ApiError> handleRange(RangeNotSatisfiableException exception) {
        return ResponseEntity.status(exception.getStatus())
            .header(HttpHeaders.CONTENT_RANGE, "bytes */" + exception.getResourceLength())
            .header(HttpHeaders.ACCEPT_RANGES, "bytes")
            .body(new ApiError(exception.getMessage(), exception.getCode()));
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApiException(ApiException exception) {
        return ResponseEntity
            .status(exception.getStatus())
            .body(new ApiError(exception.getMessage(), exception.getCode()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleTooLarge(MaxUploadSizeExceededException exception) {
        return fileTooLarge();
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ApiError> handleMultipart(MultipartException exception) {
        if (isUploadTooLarge(exception)) {
            return fileTooLarge();
        }
        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(new ApiError("File is required", ErrorCodes.FILE_REQUIRED));
    }

    @ExceptionHandler({
        MissingServletRequestPartException.class,
        MissingServletRequestParameterException.class
    })
    public ResponseEntity<ApiError> handleMissingUpload(Exception exception) {
        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(new ApiError("File is required", ErrorCodes.FILE_REQUIRED));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException exception) {
        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(new ApiError("Request body is invalid", ErrorCodes.INVALID_BODY));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException exception) {
        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(new ApiError(exception.getMessage(), ErrorCodes.INVALID_FILE));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiError> handleIllegalState(IllegalStateException exception) {
        log.error("Storage or state failure", exception);
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(new ApiError("Failed to process audio file storage", ErrorCodes.STORAGE_ERROR));
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ApiError> handleUnknownRoute(Exception exception) {
        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .body(new ApiError("Route not found", ErrorCodes.NOT_FOUND));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotAllowed(HttpRequestMethodNotSupportedException exception) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED);
        if (exception.getSupportedHttpMethods() != null && !exception.getSupportedHttpMethods().isEmpty()) {
            builder.allow(exception.getSupportedHttpMethods().toArray(new org.springframework.http.HttpMethod[0]));
        }
        return builder.body(new ApiError("Method " + exception.getMethod() + " is not allowed here", ErrorCodes.METHOD_NOT_ALLOWED));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> handleMediaType(HttpMediaTypeNotSupportedException exception) {
        return ResponseEntity
            .status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
            .body(new ApiError("Content type is not supported", ErrorCodes.INVALID_BODY));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(new ApiError("Invalid value for " + exception.getName(), ErrorCodes.INVALID_QUERY));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception exception) {
        log.error("Unexpected error", exception);
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(new ApiError("Unexpected server error", ErrorCodes.INTERNAL));
    }

    private ResponseEntity<ApiError> fileTooLarge() {
        return ResponseEntity
            .status(HttpStatus.CONTENT_TOO_LARGE)
            .body(new ApiError(
                "File exceeds the maximum upload size of " + maxFileSize,
                ErrorCodes.FILE_TOO_LARGE
            ));
    }

    private static boolean isUploadTooLarge(Throwable throwable) {
        while (throwable != null) {
            if (throwable instanceof MaxUploadSizeExceededException) {
                return true;
            }
            String type = throwable.getClass().getName();
            if (type.endsWith("SizeLimitExceededException") || type.endsWith("FileSizeLimitExceededException")) {
                return true;
            }
            throwable = throwable.getCause();
        }
        return false;
    }
}
