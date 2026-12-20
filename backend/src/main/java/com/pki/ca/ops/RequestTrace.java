package com.pki.ca.ops;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.slf4j.*;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.UUID;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTrace extends OncePerRequestFilter {
    private final Signals signals;
    public RequestTrace(Signals signals) { this.signals=signals; }
    protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws IOException,ServletException {
        String id=UUID.randomUUID().toString();
        response.setHeader("X-Request-ID",id);
        MDC.put("requestId",id);
        try { chain.doFilter(request,response); }
        finally {
            try {
                int status=response.getStatus();
                String path=request.getRequestURI();
                if((status==401 || status==403) && path.matches("/api/v1/(admin|operations|issuers|ca|crl)(/.*)?"))
                    signals.event("denied");
                MDC.put("outcome",String.valueOf(status));
                LoggerFactory.getLogger(getClass()).info("Request complete");
            } finally { MDC.clear(); }
        }
    }
}
