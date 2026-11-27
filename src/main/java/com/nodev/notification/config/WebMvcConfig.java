package com.nodev.notification.config;

import com.nodev.notification.bl.tenant.ApiKeyAuthInterceptor;
import com.nodev.notification.bl.tenant.CurrentTenantArgumentResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * Wires the API key check into Spring MVC. Only the producer-facing paths are covered;
 * the dashboard / management endpoints will use sessions instead (#28), so they are
 * deliberately NOT listed here.
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final ApiKeyAuthInterceptor apiKeyAuthInterceptor;
    private final CurrentTenantArgumentResolver currentTenantArgumentResolver;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(apiKeyAuthInterceptor)
                .addPathPatterns("/notifications", "/notifications/**", "/subscribers/**");
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(currentTenantArgumentResolver);
    }
}
