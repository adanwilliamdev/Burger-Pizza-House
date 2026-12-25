-- V6: cancelar um pedido devolve o uso do cupom.
ALTER TABLE orders ADD COLUMN coupon_id BIGINT REFERENCES coupons (id) ON DELETE SET NULL;
UPDATE orders o SET coupon_id = c.id FROM coupons c WHERE o.coupon_code = c.code;

-- Devolve os usos presos em pedidos que já estavam cancelados.
UPDATE coupons c SET used_count = GREATEST(c.used_count - x.n, 0)
FROM (SELECT coupon_id, count(*) AS n FROM orders
      WHERE status = 'CANCELLED' AND coupon_id IS NOT NULL GROUP BY coupon_id) x
WHERE x.coupon_id = c.id;
