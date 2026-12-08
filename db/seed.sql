-- Sample data. All names, emails and phone numbers are fake.
--
-- Dates are relative to now(), so the reporting queries return rows on any day.
-- "This month" rows use GREATEST(date_trunc('month', now()), now() - INTERVAL 'N hours')
-- so they never slip into last month during the first days of a month.
--
-- Fees follow the rule: 3% of amount, rounded HALF_UP to cents, minimum 2.00.

-- 4 customers: 3 send money, Chipo (id 4) has never sent a transfer -> query (c)
-- Demo sign-in: every seeded customer can sign in to the web UI with the password "wiremit-demo-2026"
-- (fake accounts, documented in the README). Only Argon2id hashes are stored, each with its own salt,
-- made with the same encoder the app uses (Spring Security Argon2PasswordEncoder, v5.8 defaults).
INSERT INTO customers (full_name, email, phone, password_hash) VALUES
    ('Tendai Moyo',     'tendai.moyo@example.com',     '+263771000001',
     '$argon2id$v=19$m=16384,t=2,p=1$xy9xow+sTKhqx4AKBP0e2w$OmIp1l8ElLCSDsgOQ+R9e87WRrz8yVNvrrf5CfCKc4U'),  -- id 1
    ('Rudo Chikwanha',  'rudo.chikwanha@example.com',  '+263772000002',
     '$argon2id$v=19$m=16384,t=2,p=1$tCJe5qWO4VXPxCNSGoAOeg$hIwOlKvOijgEq+sDHjJpej2u/6zJe+ZVuFRSue2Rwps'),  -- id 2
    ('Farai Ndlovu',    'farai.ndlovu@example.com',    '+263773000003',
     '$argon2id$v=19$m=16384,t=2,p=1$lsrjLoydeewYt2kbPr6SKQ$aa/nL8oqkrZJLodcVEKpjFWK+h7yS1At3YgfIB25EBs'),  -- id 3
    ('Chipo Mutasa',    'chipo.mutasa@example.com',    NULL,
     '$argon2id$v=19$m=16384,t=2,p=1$eWZR0oWtbWxgBS9LGepp8g$QhuDtTHDYlNzffTW29Fszr6vBYROuA2vKDD+XzF0hYQ');  -- id 4

-- 5 recipients: Tendai has 2; Chipo has one saved but has never used it
INSERT INTO recipients (customer_id, full_name, phone, country_code) VALUES
    (1, 'Nyasha Moyo',      '+263774000011', 'ZW'),  -- id 1
    (1, 'Tatenda Moyo',     '+27820000012',  'ZA'),  -- id 2
    (2, 'Kudzai Chikwanha', '+263775000013', 'ZW'),  -- id 3
    (3, 'Simba Ndlovu',     '+263776000014', 'ZW'),  -- id 4
    (4, 'Tafadzwa Mutasa',  '+447700000015', 'GB');  -- id 5

-- 12 transfers. Each recipient belongs to the sending customer (composite FK).
INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    -- PENDING, older than 1 hour -> appear in query (a)
    (1, 1,  100.00,  3.00,  103.00, 'PENDING',   now() - INTERVAL '26 hours'),                                    -- id 1
    (2, 3,   66.67,  2.00,   68.67, 'PENDING',   now() - INTERVAL '5 hours'),                                     -- id 2  (2.0001 -> 2.00)
    (3, 4,  250.00,  7.50,  257.50, 'PENDING',   now() - INTERVAL '2 hours'),                                     -- id 3
    -- PENDING, 10 minutes old -> proves query (a) excludes fresh rows
    (1, 2,   10.00,  2.00,   12.00, 'PENDING',   now() - INTERVAL '10 minutes'),                                  -- id 4  (minimum fee)
    -- PAID, this month -> drive query (b)
    (1, 1, 1000.00, 30.00, 1030.00, 'PAID',      GREATEST(date_trunc('month', now()), now() - INTERVAL '48 hours')), -- id 5
    (1, 2,  500.50, 15.02,  515.52, 'PAID',      GREATEST(date_trunc('month', now()), now() - INTERVAL '72 hours')), -- id 6  (15.015 -> 15.02)
    (2, 3,  333.33, 10.00,  343.33, 'PAID',      GREATEST(date_trunc('month', now()), now() - INTERVAL '30 hours')), -- id 7  (9.9999 -> 10.00)
    (3, 4,   50.00,  2.00,   52.00, 'PAID',      GREATEST(date_trunc('month', now()), now() - INTERVAL '20 hours')), -- id 8  (minimum fee)
    -- FAILED and CANCELLED, this month -> proves query (b) excludes them
    (2, 3,  200.00,  6.00,  206.00, 'FAILED',    GREATEST(date_trunc('month', now()), now() - INTERVAL '12 hours')), -- id 9
    (3, 4,  150.00,  4.50,  154.50, 'CANCELLED', GREATEST(date_trunc('month', now()), now() - INTERVAL '8 hours')),  -- id 10
    -- PAID, last month -> proves query (b) is this-month only
    (2, 3,  750.00, 22.50,  772.50, 'PAID',      date_trunc('month', now()) - INTERVAL '3 days'),                 -- id 11
    (3, 4,  400.00, 12.00,  412.00, 'PAID',      date_trunc('month', now()) - INTERVAL '3 days');                 -- id 12

-- Seed rows were never modified after creation.
UPDATE transfers SET updated_at = created_at;
