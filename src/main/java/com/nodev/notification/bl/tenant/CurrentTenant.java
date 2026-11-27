package com.nodev.notification.bl.tenant;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller parameter that should receive the authenticated tenant's id:
 *
 *     public ResponseEntity<...> create(@CurrentTenant Long tenantId, @Valid @RequestBody ...)
 *
 * The id is passed on explicitly from there (#38), so business code never reaches into
 * TenantContext.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentTenant {
}
