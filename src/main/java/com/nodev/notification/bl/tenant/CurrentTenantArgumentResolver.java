package com.nodev.notification.bl.tenant;

import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Spring MVC calls this to fill controller parameters annotated with @CurrentTenant.
 * It reads the tenant id the interceptor stored on the request.
 */
@Component
public class CurrentTenantArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentTenant.class)
                && Long.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Object tenantId = webRequest.getAttribute(
                ApiKeyAuthInterceptor.TENANT_ID_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);

        if (tenantId == null) {
            // The path is not covered by ApiKeyAuthInterceptor. That is a configuration
            // mistake, so fail loudly instead of passing null on.
            throw new IllegalStateException("@CurrentTenant used on a path that is not protected by "
                    + "ApiKeyAuthInterceptor - check WebMvcConfig");
        }
        return tenantId;
    }
}
