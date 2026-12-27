ALTER TABLE webhook_events
    ADD COLUMN signature_valid    BOOLEAN,
    ADD COLUMN signature_provider VARCHAR(30);
