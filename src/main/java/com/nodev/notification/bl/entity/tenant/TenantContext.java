package com.nodev.notification.bl.entity.tenant;

import com.nodev.notification.exceptionHandler.TenantNotSetException;

import java.util.Optional;
import java.util.function.Supplier;

public final class TenantContext {
    private static final ThreadLocal<Long> CURRENT = new ThreadLocal<>();

    public TenantContext() {
    }
    public static void set(Long tenantId){
        if(tenantId == null){
            throw new IllegalStateException("tenantId should not be null");
        }
        CURRENT.set(tenantId);
    }

    public static Optional<Long> current(){
        return Optional.ofNullable(CURRENT.get());
    }

    public static long require(){
        Long tenantId  = CURRENT.get();
        if(tenantId == null){
            throw new TenantNotSetException();
        }
        return tenantId;
    }

    public static void runAs(Long tenantId, Runnable work){
        Long previous = CURRENT.get();

        set(tenantId);

        try{
            work.run();
        }
        finally{
            restore(previous);
        }
    }

    public static void restore(Long previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    public static <T> T callAs(Long tenantId, Supplier<T> work){
        Long previous = CURRENT.get();
        set(tenantId);

        try{
           return work.get();
        }finally{
            restore(previous);
        }
    }

    public static void clear(){
        CURRENT.remove();
    }
}
