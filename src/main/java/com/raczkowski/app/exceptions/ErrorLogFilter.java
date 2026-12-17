package com.raczkowski.app.exceptions;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.util.ContentCachingRequestWrapper;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

@Component
public class ErrorLogFilter implements Filter {
    private static final Logger logger = LoggerFactory.getLogger(ErrorLogFilter.class);
    private static final int MAX_BODY_LOG_BYTES = 1000;
    private static final Set<String> SENSITIVE_HEADERS = Set.of("authorization", "cookie");

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        ContentCachingRequestWrapper wrappedRequest = new ContentCachingRequestWrapper(
                (HttpServletRequest) request, MAX_BODY_LOG_BYTES);
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        chain.doFilter(wrappedRequest, response);

        if (httpResponse.getStatus() == HttpServletResponse.SC_INTERNAL_SERVER_ERROR) {
            logger.error("Error occurred while processing request: {} {}",
                    wrappedRequest.getMethod(), wrappedRequest.getRequestURI());
            logger.error("Request Headers: {}", getRedactedHeaders(wrappedRequest));
            logger.error("Request Body: {}", getRedactedBody(wrappedRequest));
        }
    }

    private String getRedactedHeaders(HttpServletRequest request) {
        StringBuilder headers = new StringBuilder();
        request.getHeaderNames().asIterator().forEachRemaining(name -> {
            String value = SENSITIVE_HEADERS.contains(name.toLowerCase()) ? "[REDACTED]" : request.getHeader(name);
            headers.append(name).append(": ").append(value).append(", ");
        });
        return headers.toString();
    }

    private String getRedactedBody(ContentCachingRequestWrapper request) {
        byte[] buf = request.getContentAsByteArray();
        if (buf.length == 0) return "";
        String body = new String(buf, 0, Math.min(buf.length, MAX_BODY_LOG_BYTES), StandardCharsets.UTF_8);
        return body.replaceAll("(?i)(\"password\"\\s*:\\s*\")([^\"]*)(\")", "$1[REDACTED]$3");
    }

    @Override
    public void init(FilterConfig filterConfig) {
    }

    @Override
    public void destroy() {
    }
}
