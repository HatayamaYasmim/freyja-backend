
-- Configuração da receita recorrente
CREATE TABLE receita_recorrente (
    id BIGSERIAL PRIMARY KEY,
    grupo_id BIGINT NOT NULL,
    descricao VARCHAR(255) NOT NULL,
    periodicidade VARCHAR(20) NOT NULL,
    dia_recebimento INTEGER NOT NULL,
    data_inicio DATE NOT NULL,
    data_fim DATE,
    ativa BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT fk_receita_recorrente_grupo
        FOREIGN KEY (grupo_id)
        REFERENCES grupo(id),

    CONSTRAINT ck_receita_recorrente_periodicidade
        CHECK (periodicidade IN ('MENSAL', 'ANUAL')),

    CONSTRAINT ck_receita_recorrente_dia
        CHECK (dia_recebimento BETWEEN 1 AND 31),

    CONSTRAINT ck_receita_recorrente_datas
        CHECK (data_fim IS NULL OR data_fim >= data_inicio)
);

-- Histórico dos valores da recorrência
CREATE TABLE receita_recorrente_valor (
    id BIGSERIAL PRIMARY KEY,
    receita_recorrente_id BIGINT NOT NULL,
    competencia_inicio DATE NOT NULL,
    valor NUMERIC(15, 2) NOT NULL,

    CONSTRAINT fk_receita_recorrente_valor
        FOREIGN KEY (receita_recorrente_id)
        REFERENCES receita_recorrente(id),

    CONSTRAINT ck_receita_recorrente_valor_positivo
        CHECK (valor > 0),

    CONSTRAINT ck_receita_recorrente_valor_competencia
        CHECK (EXTRACT(DAY FROM competencia_inicio) = 1),

    CONSTRAINT uk_receita_recorrente_valor_competencia
        UNIQUE (receita_recorrente_id, competencia_inicio)
);

-- Vincular a receita mensal à recorrência de origem
ALTER TABLE receita
    ADD COLUMN receita_recorrente_id BIGINT;

ALTER TABLE receita
    ADD CONSTRAINT fk_receita_recorrente_origem
    FOREIGN KEY (receita_recorrente_id)
    REFERENCES receita_recorrente(id);

-- Uma receita gerada por recorrência em cada competência
CREATE UNIQUE INDEX uk_receita_recorrente_competencia
    ON receita (receita_recorrente_id, competencia)
    WHERE receita_recorrente_id IS NOT NULL;

CREATE INDEX idx_receita_recorrente_grupo
    ON receita_recorrente (grupo_id);

CREATE INDEX idx_receita_recorrente_valor_vigencia
    ON receita_recorrente_valor (
        receita_recorrente_id,
        competencia_inicio DESC
    );
