CREATE TABLE lab_sample (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    sample_code VARCHAR(32) NOT NULL,
    lot_code VARCHAR(32) NOT NULL,
    status VARCHAR(16) NOT NULL,
    version BIGINT NOT NULL,
    received_at_utc TIMESTAMP(6) NOT NULL,
    CONSTRAINT uq_sample_code UNIQUE (sample_code),
    CONSTRAINT ck_sample_status CHECK (status IN ('RECEIVED', 'IN_REVIEW', 'APPROVED', 'REJECTED'))
);
CREATE INDEX idx_sample_status_id ON lab_sample(status, id);

CREATE TABLE sample_event (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    sample_id BIGINT NOT NULL,
    sample_version BIGINT NOT NULL,
    from_status VARCHAR(16),
    to_status VARCHAR(16) NOT NULL,
    reason VARCHAR(200) NOT NULL,
    recorded_at_utc TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_event_sample FOREIGN KEY (sample_id) REFERENCES lab_sample(id),
    CONSTRAINT uq_sample_event_version UNIQUE (sample_id, sample_version)
);
