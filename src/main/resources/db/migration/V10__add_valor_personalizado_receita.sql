
ALTER TABLE receita
    ADD COLUMN valor_personalizado BOOLEAN NOT NULL DEFAULT FALSE;

-- Identifica receitas recorrentes que já foram alteradas
-- manualmente em relação ao valor vigente da recorrência.
UPDATE receita r
SET valor_personalizado = TRUE
WHERE r.receita_recorrente_id IS NOT NULL
  AND r.valor_previsto IS DISTINCT FROM (
      SELECT rv.valor
      FROM receita_recorrente_valor rv
      WHERE rv.receita_recorrente_id = r.receita_recorrente_id
        AND rv.competencia_inicio <= r.competencia
      ORDER BY rv.competencia_inicio DESC
      LIMIT 1
  );
