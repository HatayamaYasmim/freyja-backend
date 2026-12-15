
CREATE TABLE recebimento (
    id BIGSERIAL PRIMARY KEY,

    receita_id BIGINT NOT NULL,

    valor NUMERIC(15, 2) NOT NULL,

    data_recebimento DATE NOT NULL,

    idempotency_key VARCHAR(36),

    version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT fk_recebimento_receita
        FOREIGN KEY (receita_id)
        REFERENCES receita(id),

    CONSTRAINT ck_recebimento_valor
        CHECK (valor > 0),

    CONSTRAINT uk_recebimento_idempotency_key
        UNIQUE (idempotency_key)
);

CREATE INDEX idx_recebimento_receita_data
    ON recebimento (
        receita_id,
        data_recebimento,
        id
    );
