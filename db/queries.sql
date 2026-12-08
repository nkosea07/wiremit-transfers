-- (a) PENDING transfers older than 1 hour, with customer and recipient names
SELECT t.id, c.full_name AS customer_name, r.full_name AS recipient_name,
       t.amount, t.fee, t.total, t.created_at,
       date_trunc('minute', now() - t.created_at) AS pending_for
FROM transfers t
JOIN customers  c ON c.id = t.customer_id
JOIN recipients r ON r.id = t.recipient_id
WHERE t.status = 'PENDING'
  AND t.created_at < now() - INTERVAL '1 hour'
ORDER BY t.created_at;            -- oldest first: most urgent

-- (b) Total amount and fees per customer this month, highest first
--     Excludes CANCELLED and FAILED (no money moved). For PAID-only use: t.status = 'PAID'
SELECT c.id, c.full_name,
       COUNT(*)      AS transfer_count,
       SUM(t.amount) AS total_amount,
       SUM(t.fee)    AS total_fees
FROM transfers t
JOIN customers c ON c.id = t.customer_id
WHERE t.created_at >= date_trunc('month', now())
  AND t.created_at <  date_trunc('month', now()) + INTERVAL '1 month'
  AND t.status NOT IN ('CANCELLED', 'FAILED')
GROUP BY c.id, c.full_name
ORDER BY total_amount DESC, total_fees DESC;

-- (c) Customers who have never sent a transfer
SELECT c.id, c.full_name, c.email
FROM customers c
WHERE NOT EXISTS (SELECT 1 FROM transfers t WHERE t.customer_id = c.id)
ORDER BY c.full_name;
