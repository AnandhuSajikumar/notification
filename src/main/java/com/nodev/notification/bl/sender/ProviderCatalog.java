package com.nodev.notification.bl.sender;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.exceptionHandler.UnknownProviderException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The fixed list of providers the platform supports (#18, #19): every ProviderAdapter in the
 * code, found by medium and provider type. Gateway management uses it to check that a tenant
 * picked a real provider and to ask that provider's adapter to validate the gateway.
 *
 * Provider types are matched exactly (they are stable lowercase identifiers such as "smtp").
 * Two adapters for the same medium and provider type are a mistake in the code, so the
 * application refuses to start. Immutable after construction, so safe to share between threads.
 * Same shape as MessageBuilderRegistry, including the ObjectProvider (Spring cannot inject a List
 * of beans when none exist yet).
 */
@Component
public class ProviderCatalog {

    private record Key(Channel medium, String providerType) {
    }

    private final Map<Key, ProviderAdapter<?>> adapters;

    @Autowired
    public ProviderCatalog(ObjectProvider<ProviderAdapter<?>> providers) {
        this(providers.orderedStream().toList());
    }

    public ProviderCatalog(List<ProviderAdapter<?>> all) {
        Map<Key, ProviderAdapter<?>> byKey = new HashMap<>();
        for (ProviderAdapter<?> adapter : all) {
            Key key = new Key(adapter.channel(), adapter.providerType());
            if (byKey.putIfAbsent(key, adapter) != null) {
                throw new IllegalArgumentException("Two adapters registered for provider type '"
                        + adapter.providerType() + "' on " + adapter.channel());
            }
        }
        this.adapters = Map.copyOf(byKey);
    }

    /** The adapter for this medium and provider type, or UnknownProviderException (400). */
    public ProviderAdapter<?> require(Channel medium, String providerType) {
        ProviderAdapter<?> adapter = adapters.get(new Key(medium, providerType));
        if (adapter == null) {
            throw new UnknownProviderException(medium, providerType);
        }
        return adapter;
    }
}
