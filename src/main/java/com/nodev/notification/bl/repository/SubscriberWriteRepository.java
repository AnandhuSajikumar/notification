package com.nodev.notification.bl.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Objects;

@Repository
@RequiredArgsConstructor
public class SubscriberWriteRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    private static final String UPSERT_SQL = """
            INSERT INTO subscribers (
                tenant_id,
                recipient_id,
                email,
                phone,
                push_token
            )
            VALUES (
                :tenantId,
                :recipientId,
                :email,
                :phone,
                :pushToken
            )
            ON CONFLICT (tenant_id, recipient_id)
            DO UPDATE SET
                email = COALESCE(EXCLUDED.email, subscribers.email),
                phone = COALESCE(EXCLUDED.phone, subscribers.phone),
                push_token = COALESCE(EXCLUDED.push_token, subscribers.push_token),
                updated_at = CURRENT_TIMESTAMP
            RETURNING id
            """;

    public Long upsert(Long tenantId, String recipientId,
                       String email, String phone, String pushToken) {

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", tenantId)
                .addValue("recipientId", recipientId)
                .addValue("email", email)
                .addValue("phone", phone)
                .addValue("pushToken", pushToken);

        return Objects.requireNonNull(
                jdbcTemplate.queryForObject(UPSERT_SQL, params, Long.class),
                "Subscriber upsert returned a null ID"
        );
    }
}
