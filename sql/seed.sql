-- Sample data for the transfers service. All people, emails and phone numbers are fake.
-- Load after schema.sql.
--
-- Ids are GENERATED ALWAYS, so rows are looked up by email (customers) and full_name
-- (recipients). Dates are relative to now(), so the data stays valid whenever it is loaded.
-- "This month" starts at midnight in Harare, whatever the session time zone is.
--
-- What the transfers cover (# is the number in the comment above each row):
--   * All four statuses: PAID, PENDING, FAILED, CANCELLED.
--   * PENDING older than 1 hour: #5 and #6. PENDING newer than 1 hour: #7.
--   * This month (#1 to #4, Tariro and Farai both active) and earlier months (#8 to #10).
--   * Fee at the 2.00 minimum (#4, #5, #7, #9), 3% of the amount (#1, #3, #6, #10),
--     the 30.00 maximum (#8) and half-up rounding (#2: 2.265 -> 2.27).
--   * Tatenda Mutasa has no transfers.

-- Customers. Tatenda is the one who has never sent a transfer.
INSERT INTO customers (full_name, email) VALUES
    ('Tariro Moyo',     'tariro.moyo@example.com'),
    ('Farai Chikwanha', 'farai.chikwanha@example.com'),
    ('Rudo Makoni',     'rudo.makoni@example.com'),
    ('Tatenda Mutasa',  'tatenda.mutasa@example.com');

-- Saved recipients: two for Tariro, one each for Farai and Rudo.
INSERT INTO recipients (customer_id, full_name, phone) VALUES
    ((SELECT id FROM customers WHERE email = 'tariro.moyo@example.com'),
     'Nyasha Chigumba', '+263770000001'),
    ((SELECT id FROM customers WHERE email = 'tariro.moyo@example.com'),
     'Tendai Mapfumo',  '+263770000002'),
    ((SELECT id FROM customers WHERE email = 'farai.chikwanha@example.com'),
     'Kudzai Dzvairo',  '+263770000003'),
    ((SELECT id FROM customers WHERE email = 'rudo.makoni@example.com'),
     'Rufaro Gumbo',    '+263770000004');

-- Transfers made early in the current month.

-- #1 Tariro -> Nyasha: paid, plain 3% fee.
INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    ((SELECT id FROM customers WHERE email = 'tariro.moyo@example.com'),
     (SELECT id FROM recipients WHERE full_name = 'Nyasha Chigumba'),
     100.00, 3.00, 103.00, 'PAID', date_trunc('month', now(), 'Africa/Harare') + interval '10 minutes');

-- #2 Tariro -> Tendai: paid, fee rounded half-up (2.265 -> 2.27).
INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    ((SELECT id FROM customers WHERE email = 'tariro.moyo@example.com'),
     (SELECT id FROM recipients WHERE full_name = 'Tendai Mapfumo'),
     75.50, 2.27, 77.77, 'PAID', date_trunc('month', now(), 'Africa/Harare') + interval '20 minutes');

-- #3 Farai -> Kudzai: paid, plain 3% fee.
INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    ((SELECT id FROM customers WHERE email = 'farai.chikwanha@example.com'),
     (SELECT id FROM recipients WHERE full_name = 'Kudzai Dzvairo'),
     250.00, 7.50, 257.50, 'PAID', date_trunc('month', now(), 'Africa/Harare') + interval '30 minutes');

-- #4 Farai -> Kudzai: failed, smallest allowed amount, minimum fee.
INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    ((SELECT id FROM customers WHERE email = 'farai.chikwanha@example.com'),
     (SELECT id FROM recipients WHERE full_name = 'Kudzai Dzvairo'),
     10.00, 2.00, 12.00, 'FAILED', date_trunc('month', now(), 'Africa/Harare') + interval '40 minutes');

-- Pending transfers, aged relative to now.

-- #5 Tariro -> Nyasha: pending for 3 hours (older than 1 hour), minimum fee.
INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    ((SELECT id FROM customers WHERE email = 'tariro.moyo@example.com'),
     (SELECT id FROM recipients WHERE full_name = 'Nyasha Chigumba'),
     66.67, 2.00, 68.67, 'PENDING', now() - interval '3 hours');

-- #6 Rudo -> Rufaro: pending for 2 days (older than 1 hour).
INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    ((SELECT id FROM customers WHERE email = 'rudo.makoni@example.com'),
     (SELECT id FROM recipients WHERE full_name = 'Rufaro Gumbo'),
     400.00, 12.00, 412.00, 'PENDING', now() - interval '2 days');

-- #7 Farai -> Kudzai: pending for only 20 minutes, so not yet older than 1 hour.
INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    ((SELECT id FROM customers WHERE email = 'farai.chikwanha@example.com'),
     (SELECT id FROM recipients WHERE full_name = 'Kudzai Dzvairo'),
     50.00, 2.00, 52.00, 'PENDING', now() - interval '20 minutes');

-- Transfers from earlier months.

-- #8 Rudo -> Rufaro: cancelled, largest allowed amount, maximum fee.
INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    ((SELECT id FROM customers WHERE email = 'rudo.makoni@example.com'),
     (SELECT id FROM recipients WHERE full_name = 'Rufaro Gumbo'),
     1000.00, 30.00, 1030.00, 'CANCELLED', date_trunc('month', now(), 'Africa/Harare') - interval '5 days');

-- #9 Tariro -> Tendai: paid, minimum fee.
INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    ((SELECT id FROM customers WHERE email = 'tariro.moyo@example.com'),
     (SELECT id FROM recipients WHERE full_name = 'Tendai Mapfumo'),
     20.00, 2.00, 22.00, 'PAID', date_trunc('month', now(), 'Africa/Harare') - interval '12 days');

-- #10 Rudo -> Rufaro: paid, 40 days before this month began.
INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status, created_at) VALUES
    ((SELECT id FROM customers WHERE email = 'rudo.makoni@example.com'),
     (SELECT id FROM recipients WHERE full_name = 'Rufaro Gumbo'),
     150.00, 4.50, 154.50, 'PAID', date_trunc('month', now(), 'Africa/Harare') - interval '40 days');
