-- V5: estorno de pedidos pagos, custo gravado no item vendido e revogação de sessões.

-- ------------------------------------------------------------------ estornos
CREATE TABLE refunds (
    id         BIGSERIAL PRIMARY KEY,
    order_id   BIGINT         NOT NULL UNIQUE REFERENCES orders (id) ON DELETE CASCADE,
    amount     NUMERIC(12, 2) NOT NULL CHECK (amount >= 0),
    method     VARCHAR(20)    NOT NULL,
    -- NULL apenas em estornos antigos cujo autor não foi encontrado na auditoria.
    user_id    BIGINT         REFERENCES users (id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_refunds_method CHECK (method IN
        ('CASH', 'CREDIT_CARD', 'DEBIT_CARD', 'PIX', 'IFOOD', 'MEAL_TICKET'))
);
CREATE INDEX ix_refunds_created_at ON refunds (created_at);

-- Pedidos pagos e já cancelados: estorno na data do cancelamento, na forma do pagamento original.
-- Autor e data vêm da auditoria; sem registro, vale a última alteração do pedido e o autor fica vazio.
INSERT INTO refunds (order_id, amount, method, user_id, created_at)
SELECT o.id, o.total, o.payment_method, a.user_id, COALESCE(a.created_at, o.updated_at)
FROM orders o
LEFT JOIN LATERAL (
    SELECT l.user_id, l.created_at FROM audit_logs l
    WHERE l.entity = 'Order' AND l.entity_id = o.id::text
      AND l.action = 'UPDATE_ORDER_STATUS' AND l.details LIKE '% para CANCELLED%'
    ORDER BY l.created_at DESC LIMIT 1
) a ON TRUE
WHERE o.status = 'CANCELLED' AND o.paid;

-- ------------------------------------------------------------ custo no item
ALTER TABLE order_items ADD COLUMN unit_cost NUMERIC(12, 4) NOT NULL DEFAULT 0;
-- Congela o histórico com o custo cadastrado hoje (o mesmo número que os relatórios já mostravam).
UPDATE order_items oi SET unit_cost = p.cost FROM products p WHERE p.id = oi.product_id;

-- ------------------------------------------------------------------- sessões
-- Muda a cada troca de senha ou desativação; sessões e tokens antigos deixam de valer.
ALTER TABLE users ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;
