package com.nodev.notification.bl.tenant;

import com.nodev.notification.bl.entity.Tenant;
import com.nodev.notification.bl.service.ApiKeyAuthService;
import com.nodev.notification.exceptionHandler.InvalidApiKeyException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Runs before a controller method for the API-key-protected paths. A HandlerInterceptor
 * (not a servlet Filter) on purpose: an exception thrown here IS handled by
 * GlobalExceptionHandler, so a 401/403 comes out in the same format as every other error.
 *
 * It does two things with the tenant (#38):
 *  - stores the id as a request attribute, which the controller receives as an explicit
 *    parameter (see CurrentTenantArgumentResolver);
 *  - sets TenantContext, which only the database hook reads.
 */
@Component
@RequiredArgsConstructor
public class ApiKeyAuthInterceptor implements HandlerInterceptor {

    public static final String TENANT_ID_ATTRIBUTE = ApiKeyAuthInterceptor.class.getName() + ".tenantId";

    private static final String BEARER_PREFIX = "Bearer ";

    private final ApiKeyAuthService apiKeyAuthService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse httpServletResponse,
                             Object handler){

        TenantContext.clear();

        String rawKey = extractBearerToken(request);
        Long tenantId = apiKeyAuthService.authenticate(rawKey);

        request.setAttribute(TENANT_ID_ATTRIBUTE, tenantId);

        TenantContext.set(tenantId);

        return true;

    }

    // Runs after the response is done, including when the controller threw.
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        TenantContext.clear();
    }

    private static String extractBearerToken(HttpServletRequest request){
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        if(header == null || !header.regionMatches(
                true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            throw new InvalidApiKeyException();
        }

        String token  = header.substring(BEARER_PREFIX.length()).trim();
        if(token.isEmpty()){
            throw new InvalidApiKeyException();
        }

        return token;
    }

}
