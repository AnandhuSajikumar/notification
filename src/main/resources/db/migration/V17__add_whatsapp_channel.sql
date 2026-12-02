-- WhatsApp becomes a supported medium (#44). The Channel enum gains WHATSAPP, and every
-- CHECK constraint that lists the allowed channels must allow it too. (The notification
-- table no longer has a channel column - V12 dropped it - so it needs no change.)

ALTER TABLE gateways DROP CONSTRAINT chk_gateway_medium;
ALTER TABLE gateways
    ADD CONSTRAINT chk_gateway_medium CHECK (medium IN ('EMAIL', 'SMS', 'PUSH', 'WHATSAPP'));

ALTER TABLE templates DROP CONSTRAINT chk_template_channel;
ALTER TABLE templates
    ADD CONSTRAINT chk_template_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH', 'WHATSAPP'));

ALTER TABLE delivery_attempts DROP CONSTRAINT chk_delivery_channel;
ALTER TABLE delivery_attempts
    ADD CONSTRAINT chk_delivery_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH', 'WHATSAPP'));
