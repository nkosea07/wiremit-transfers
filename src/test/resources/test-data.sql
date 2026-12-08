-- Small, fixed data set for the integration tests. Runs before every test.
TRUNCATE idempotency_keys, transfers, recipients, customers RESTART IDENTITY CASCADE;

INSERT INTO customers (full_name, email) VALUES
    ('Tendai Moyo',    'tendai.moyo@example.com'),     -- id 1
    ('Rudo Chikwanha', 'rudo.chikwanha@example.com'),  -- id 2
    ('Farai Ndlovu',   'farai.ndlovu@example.com');    -- id 3, no recipients or transfers

INSERT INTO recipients (customer_id, full_name, country_code) VALUES
    (1, 'Nyasha Moyo',      'ZW'),  -- id 1
    (2, 'Kudzai Chikwanha', 'ZW'),  -- id 2, belongs to Rudo
    (1, 'Tatenda Moyo',     'ZA');  -- id 3

INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    (1, 1, 100.00, 3.00, 103.00, 'PENDING', '2026-01-01 10:00:00+00'),  -- id 1
    (1, 3,  50.00, 2.00,  52.00, 'PAID',    '2026-01-02 10:00:00+00'),  -- id 2
    (1, 1,  20.00, 2.00,  22.00, 'PENDING', '2026-01-03 10:00:00+00'),  -- id 3 (newest of customer 1)
    (2, 2, 200.00, 6.00, 206.00, 'FAILED',  '2026-01-02 12:00:00+00');  -- id 4
