package facebook.exeptions;

import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.boot.web.servlet.error.DefaultErrorAttributes;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.WebRequest;

import java.time.Instant;
import java.util.Map;

/** Errors that never reach ExceptionHandlers: 401 and 403 from security, unknown addresses, unexpected failures. */
@Component
public class ApiErrorAttributes extends DefaultErrorAttributes {

    @Override
    public Map<String, Object> getErrorAttributes(WebRequest request, ErrorAttributeOptions options) {
        Map<String, Object> attributes = super.getErrorAttributes(request, options);
        HttpStatus status = HttpStatus.resolve((Integer) attributes.get("status"));
        attributes.put("timestamp", Instant.now());
        attributes.put("message", ApiError.defaultMessage(status == null ? HttpStatus.INTERNAL_SERVER_ERROR : status));
        return attributes;
    }
}
