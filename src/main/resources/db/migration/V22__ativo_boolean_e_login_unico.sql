-- A V8 criou "ativo" como texto, mas a entidade usa Boolean.
-- Contas anteriores a coluna ficaram sem valor: nunca foram desativadas, entao valem como ativas.
ALTER TABLE clientes ALTER COLUMN ativo DROP DEFAULT;
ALTER TABLE clientes
    ALTER COLUMN ativo TYPE BOOLEAN
    USING (LOWER(TRIM(COALESCE(ativo::TEXT, 'true'))) NOT IN ('false', 'f', '0'));
ALTER TABLE clientes ALTER COLUMN ativo SET DEFAULT TRUE;
ALTER TABLE clientes ALTER COLUMN ativo SET NOT NULL;

-- A V6 trocou "email" (unico) por "login" sem levar a regra junto
CREATE UNIQUE INDEX usuarios_login_unico ON usuarios (LOWER(login));
