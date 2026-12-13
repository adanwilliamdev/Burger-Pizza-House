-- V4: novos módulos — clientes, fornecedores, compras (entrada de estoque), despesas/financeiro e cupons.

-- ------------------------------------------------------------------ clientes
CREATE TABLE customers (
    id           BIGSERIAL PRIMARY KEY,
    name         VARCHAR(150) NOT NULL,
    phone        VARCHAR(30),
    -- Só os dígitos do telefone: é a chave para reconhecer o mesmo cliente em pedidos diferentes.
    phone_digits VARCHAR(20),
    address      VARCHAR(255),
    notes        TEXT,
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
-- Vários NULL são permitidos (cliente sem telefone); telefones preenchidos nunca se repetem.
CREATE UNIQUE INDEX ux_customers_phone_digits ON customers (phone_digits);
CREATE INDEX ix_customers_name ON customers (lower(name));

ALTER TABLE orders ADD COLUMN customer_id BIGINT REFERENCES customers (id) ON DELETE SET NULL;
ALTER TABLE orders ADD COLUMN coupon_code VARCHAR(40);
CREATE INDEX ix_orders_customer_id ON orders (customer_id);

-- Aproveita o histórico: cada telefone já usado em pedidos vira um cliente (dados do pedido mais recente).
INSERT INTO customers (name, phone, phone_digits, address, created_at, updated_at)
SELECT DISTINCT ON (d.digits)
       COALESCE(NULLIF(trim(o.customer_name), ''), 'Cliente ' || d.digits),
       o.customer_phone, d.digits, o.customer_address, now(), now()
FROM orders o
CROSS JOIN LATERAL (SELECT regexp_replace(o.customer_phone, '\D', '', 'g') AS digits) d
WHERE o.customer_phone IS NOT NULL AND length(d.digits) BETWEEN 8 AND 20
ORDER BY d.digits, o.created_at DESC;

UPDATE orders o SET customer_id = c.id
FROM customers c
WHERE o.customer_phone IS NOT NULL
  AND c.phone_digits = regexp_replace(o.customer_phone, '\D', '', 'g');

-- --------------------------------------------------------------- fornecedores
CREATE TABLE suppliers (
    id         BIGSERIAL PRIMARY KEY,
    name       VARCHAR(150) NOT NULL,
    phone      VARCHAR(30),
    email      VARCHAR(255),
    notes      TEXT,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_suppliers_name ON suppliers (lower(name));

-- ------------------------------------------------------------------- compras
CREATE TABLE purchases (
    id             BIGSERIAL PRIMARY KEY,
    supplier_id    BIGINT         REFERENCES suppliers (id) ON DELETE RESTRICT,
    user_id        BIGINT         NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    invoice_number VARCHAR(60),
    total          NUMERIC(12, 2) NOT NULL,
    note           TEXT,
    purchased_on   DATE           NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now()
);
CREATE INDEX ix_purchases_purchased_on ON purchases (purchased_on);
CREATE INDEX ix_purchases_supplier_id ON purchases (supplier_id);

CREATE TABLE purchase_items (
    id            BIGSERIAL PRIMARY KEY,
    purchase_id   BIGINT         NOT NULL REFERENCES purchases (id) ON DELETE CASCADE,
    ingredient_id BIGINT         NOT NULL REFERENCES ingredients (id) ON DELETE RESTRICT,
    quantity      NUMERIC(14, 4) NOT NULL CHECK (quantity > 0),
    unit_cost     NUMERIC(12, 4) NOT NULL CHECK (unit_cost >= 0),
    total_cost    NUMERIC(12, 2) NOT NULL
);
CREATE INDEX ix_purchase_items_purchase_id ON purchase_items (purchase_id);
CREATE INDEX ix_purchase_items_ingredient_id ON purchase_items (ingredient_id);

-- A entrada de mercadoria entra no livro-razão do estoque com motivo próprio.
ALTER TABLE stock_movements DROP CONSTRAINT IF EXISTS ck_stock_movements_reason;
ALTER TABLE stock_movements ADD CONSTRAINT ck_stock_movements_reason
    CHECK (reason IN ('ORDER', 'ORDER_CANCEL', 'MANUAL_ADD', 'MANUAL_REMOVE', 'PURCHASE'));

-- ------------------------------------------------------------------ despesas
CREATE TABLE expenses (
    id          BIGSERIAL PRIMARY KEY,
    description VARCHAR(200)   NOT NULL,
    category    VARCHAR(20)    NOT NULL,
    amount      NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    due_date    DATE           NOT NULL,
    paid        BOOLEAN        NOT NULL DEFAULT FALSE,
    paid_at     TIMESTAMPTZ,
    supplier_id BIGINT         REFERENCES suppliers (id) ON DELETE SET NULL,
    purchase_id BIGINT         REFERENCES purchases (id) ON DELETE SET NULL,
    user_id     BIGINT         NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    note        TEXT,
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_expenses_category CHECK (category IN
        ('INGREDIENTS', 'RENT', 'PAYROLL', 'UTILITIES', 'MARKETING', 'TAXES', 'MAINTENANCE', 'DELIVERY', 'OTHER'))
);
CREATE INDEX ix_expenses_due_date ON expenses (due_date);
CREATE INDEX ix_expenses_paid_due ON expenses (paid, due_date);
CREATE INDEX ix_expenses_paid_at ON expenses (paid_at);

-- -------------------------------------------------------------------- cupons
CREATE TABLE coupons (
    id             BIGSERIAL PRIMARY KEY,
    code           VARCHAR(40)    NOT NULL,
    description    VARCHAR(200),
    discount_type  VARCHAR(10)    NOT NULL,
    discount_value NUMERIC(12, 2) NOT NULL CHECK (discount_value > 0),
    min_order      NUMERIC(12, 2) NOT NULL DEFAULT 0,
    max_uses       INTEGER,
    used_count     INTEGER        NOT NULL DEFAULT 0,
    valid_until    DATE,
    active         BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_coupons_type CHECK (discount_type IN ('PERCENT', 'FIXED')),
    CONSTRAINT ck_coupons_percent CHECK (discount_type <> 'PERCENT' OR discount_value <= 100)
);
-- O código é gravado em maiúsculas pela aplicação.
CREATE UNIQUE INDEX ux_coupons_code ON coupons (code);
