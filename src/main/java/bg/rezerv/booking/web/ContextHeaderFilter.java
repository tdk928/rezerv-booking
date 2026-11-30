package bg.rezerv.booking.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Слага userId/correlationId от gateway headers в MDC за логовете. */
@Component
public class ContextHeaderFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ContextHeaderFilter.class);

    static final String MDC_USER_ID = "userId";
    static final String MDC_CORRELATION_ID = "correlationId";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String correlationId = request.getHeader(ContextHeaders.CORRELATION_ID);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }
        String userId = request.getHeader(ContextHeaders.USER_ID);
        try {
            MDC.put(MDC_CORRELATION_ID, correlationId);
            if (userId != null) {
                MDC.put(MDC_USER_ID, userId);
            }
            request.setAttribute(RequestContext.ATTRIBUTE, RequestContext.from(request));
            response.setHeader(ContextHeaders.CORRELATION_ID, correlationId);
            filterChain.doFilter(request, response);
            log.info("{} {} -> {}", request.getMethod(), request.getRequestURI(), response.getStatus());
        } finally {
            MDC.remove(MDC_CORRELATION_ID);
            MDC.remove(MDC_USER_ID);
        }
    }
}
