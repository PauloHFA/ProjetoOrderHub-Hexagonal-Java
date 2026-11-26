-- ============================================================================
-- V1__create_initial_schema.sql
-- Order Hub: Esquema Relacional PostgreSQL Inicial (ARQ-40 a ARQ-43)
-- ============================================================================

-- 1. Tabela de Pedidos (Agregado Raiz)
CREATE TABLE IF NOT EXISTS pedidos (
    id UUID PRIMARY KEY,
    cliente_id UUID NOT NULL,
    cliente_email VARCHAR(255) NOT NULL,
    status VARCHAR(30) NOT NULL,
    total_valor NUMERIC(19, 4) NOT NULL,
    total_moeda VARCHAR(3) NOT NULL,
    versao INTEGER NOT NULL DEFAULT 1,
    criado_em TIMESTAMPTZ NOT NULL,
    atualizado_em TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_pedidos_cliente_id ON pedidos (cliente_id);
CREATE INDEX IF NOT EXISTS idx_pedidos_status ON pedidos (status);
CREATE INDEX IF NOT EXISTS idx_pedidos_criado_em ON pedidos (criado_em);

-- 2. Tabela de Itens do Pedido (Entidade Interna)
CREATE TABLE IF NOT EXISTS pedido_itens (
    id UUID PRIMARY KEY,
    pedido_id UUID NOT NULL REFERENCES pedidos(id) ON DELETE CASCADE,
    sku VARCHAR(50) NOT NULL,
    quantidade INTEGER NOT NULL,
    preco_unitario_valor NUMERIC(19, 4) NOT NULL,
    preco_unitario_moeda VARCHAR(3) NOT NULL,
    CONSTRAINT uq_pedido_sku UNIQUE (pedido_id, sku)
);

CREATE INDEX IF NOT EXISTS idx_pedido_itens_pedido_id ON pedido_itens (pedido_id);

-- 3. Tabela de Eventos de Domínio (Transactional Outbox - ARQ-50)
CREATE TABLE IF NOT EXISTS eventos_dominio (
    id UUID PRIMARY KEY,
    tipo VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    aggregate_id UUID NOT NULL,
    aggregate_version INTEGER NOT NULL,
    ocorrido_em TIMESTAMPTZ NOT NULL,
    publicado_em TIMESTAMPTZ,
    tentativas INTEGER NOT NULL DEFAULT 0,
    erro_ultima_tentativa TEXT
);

CREATE INDEX IF NOT EXISTS idx_eventos_aggregate_id ON eventos_dominio (aggregate_id);
CREATE INDEX IF NOT EXISTS idx_eventos_publicado_em ON eventos_dominio (publicado_em);
CREATE INDEX IF NOT EXISTS idx_eventos_outbox_pendentes ON eventos_dominio (publicado_em, tentativas);

-- 4. Tabela de Chaves de Idempotência (ARQ-52)
CREATE TABLE IF NOT EXISTS chaves_idempotencia (
    chave VARCHAR(100) PRIMARY KEY,
    pedido_id UUID REFERENCES pedidos(id) ON DELETE SET NULL,
    criado_em TIMESTAMPTZ NOT NULL,
    expira_em TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_chaves_idempotencia_expira_em ON chaves_idempotencia (expira_em);

-- 5. Tabela de Reservas de Estoque
CREATE TABLE IF NOT EXISTS reservas_estoque (
    id UUID PRIMARY KEY,
    pedido_id UUID NOT NULL REFERENCES pedidos(id) ON DELETE CASCADE,
    sku VARCHAR(50) NOT NULL,
    quantidade INTEGER NOT NULL,
    status VARCHAR(30) NOT NULL,
    criado_em TIMESTAMPTZ NOT NULL,
    confirmado_em TIMESTAMPTZ,
    liberado_em TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_reservas_pedido_id ON reservas_estoque (pedido_id);
CREATE INDEX IF NOT EXISTS idx_reservas_sku ON reservas_estoque (sku);
CREATE INDEX IF NOT EXISTS idx_reservas_status ON reservas_estoque (status);

-- 6. Tabela de Pagamentos
CREATE TABLE IF NOT EXISTS pagamentos (
    id UUID PRIMARY KEY,
    pedido_id UUID NOT NULL REFERENCES pedidos(id) ON DELETE CASCADE,
    gateway VARCHAR(50) NOT NULL,
    gateway_transaction_id VARCHAR(100),
    valor NUMERIC(19, 4) NOT NULL,
    moeda VARCHAR(3) NOT NULL,
    status VARCHAR(30) NOT NULL,
    metadata JSONB,
    criado_em TIMESTAMPTZ NOT NULL,
    atualizado_em TIMESTAMPTZ NOT NULL,
    confirmado_em TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_pagamentos_pedido_id ON pagamentos (pedido_id);
CREATE INDEX IF NOT EXISTS idx_pagamentos_gateway_tx_id ON pagamentos (gateway_transaction_id);
CREATE INDEX IF NOT EXISTS idx_pagamentos_status ON pagamentos (status);

-- 7. Tabela de Webhooks de Pagamento Recebidos (Idempotência Externa)
CREATE TABLE IF NOT EXISTS webhooks_pagamento (
    id UUID PRIMARY KEY,
    gateway VARCHAR(50) NOT NULL,
    evento_tipo VARCHAR(100) NOT NULL,
    gateway_event_id VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(30) NOT NULL,
    erro_processamento TEXT,
    recebido_em TIMESTAMPTZ NOT NULL,
    processado_em TIMESTAMPTZ,
    CONSTRAINT uq_webhook_gateway_event UNIQUE (gateway, gateway_event_id)
);

CREATE INDEX IF NOT EXISTS idx_webhooks_status ON webhooks_pagamento (status);
CREATE INDEX IF NOT EXISTS idx_webhooks_recebido_em ON webhooks_pagamento (recebido_em);
