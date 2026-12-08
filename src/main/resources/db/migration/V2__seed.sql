-- Seed data for mytaxi (local dev / demo).
-- All demo accounts use the password: mytaxi123


INSERT INTO app_user (username, email, password_hash, full_name, phone, role, status, created_at, updated_at) VALUES
  ('owner1','owner@mytaxi.test','$2a$10$lakCwoSSHue8iCNbQFYWHep3FmAiNvwrsKDKC/Y6TZCeOB0g/u96e','Thabo Mokoena','0821000001','OWNER','ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('driver1','driver1@mytaxi.test','$2a$10$lakCwoSSHue8iCNbQFYWHep3FmAiNvwrsKDKC/Y6TZCeOB0g/u96e','Sipho Dlamini','0821000002','DRIVER','ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('driver2','driver2@mytaxi.test','$2a$10$lakCwoSSHue8iCNbQFYWHep3FmAiNvwrsKDKC/Y6TZCeOB0g/u96e','Naledi Khumalo','0821000003','DRIVER','ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('driver3','driver3@mytaxi.test','$2a$10$lakCwoSSHue8iCNbQFYWHep3FmAiNvwrsKDKC/Y6TZCeOB0g/u96e','Johan van Wyk','0821000004','DRIVER','ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('passenger1','passenger1@mytaxi.test','$2a$10$lakCwoSSHue8iCNbQFYWHep3FmAiNvwrsKDKC/Y6TZCeOB0g/u96e','Lerato Nkosi','0821000005','PASSENGER','ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('passenger2','passenger2@mytaxi.test','$2a$10$lakCwoSSHue8iCNbQFYWHep3FmAiNvwrsKDKC/Y6TZCeOB0g/u96e','Ayesha Patel','0821000006','PASSENGER','ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO owner (user_id, created_at, updated_at) SELECT id, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP FROM app_user WHERE username = 'owner1';

INSERT INTO taxi (registration, model, seats, owner_id, status, colour, created_at, updated_at) VALUES
  ('MT 001 GP', 'Toyota Corolla Quest', 4, 1, 'OFFLINE', '#f5c518', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('MT 002 GP', 'Toyota Avanza', 6, 1, 'OFFLINE', '#3b82f6', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('MT 003 GP', 'Hyundai Grand i10', 4, 1, 'OFFLINE', '#22c55e', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO driver (user_id, owner_id, taxi_id, online, checked_in_today, last_lat, last_lng, created_at, updated_at) VALUES
  ((SELECT id FROM app_user WHERE username = 'driver1'), 1, 1, FALSE, FALSE, -26.2045, 28.0400, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ((SELECT id FROM app_user WHERE username = 'driver2'), 1, 2, FALSE, FALSE, -26.2050, 28.0520, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ((SELECT id FROM app_user WHERE username = 'driver3'), 1, 3, FALSE, FALSE, -26.2035, 28.0455, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO passenger (user_id, wallet_balance, on_road, created_at, updated_at) VALUES
  ((SELECT id FROM app_user WHERE username = 'passenger1'), 120.00, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ((SELECT id FROM app_user WHERE username = 'passenger2'), 18.50, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO location (name, lat, lng, road_km, created_at, updated_at) VALUES
  ('Main Rd & 1st Ave', -26.2030, 28.0380, 0.0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('Main Rd & Oxford', -26.2036, 28.0420, 1.2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('Main Rd & Jan Smuts', -26.2041, 28.0460, 2.6, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('Main Rd & Bolton', -26.2048, 28.0500, 4.1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('Main Rd & Glenhove', -26.2055, 28.0550, 5.9, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('Main Rd & Corlett', -26.2062, 28.0600, 7.4, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('Main Rd & William Nicol', -26.2070, 28.0660, 9.3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO discount (passenger_id, label, percentage, valid_from, valid_to, created_at, updated_at) VALUES
  (1, 'Loyal rider 10%', 10.00, CURRENT_DATE - 30, CURRENT_DATE + 60, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (1, 'Birthday month 20%', 20.00, CURRENT_DATE - 5, CURRENT_DATE + 20, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (2, 'Weekend special 15%', 15.00, CURRENT_DATE - 1, CURRENT_DATE + 6, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

-- A few finished trips so the owner dashboard has numbers on first run.
INSERT INTO trip (passenger_id, driver_id, taxi_id, pickup_name, pickup_lat, pickup_lng, dropoff_name, dropoff_lat, dropoff_lng,
                  distance_km, fare, discount_amount, amount_due, payment_method, status, accepted_at, started_at, completed_at,
                  created_at, updated_at)
VALUES
  (1, 1, 1, 'Main Rd & 1st Ave', -26.2030, 28.0380, 'Main Rd & Glenhove', -26.2055, 28.0550,
   5.90, 83.75, 16.75, 67.00, 'CASH', 'COMPLETED',
   CURRENT_TIMESTAMP - INTERVAL '1' DAY, CURRENT_TIMESTAMP - INTERVAL '1' DAY, CURRENT_TIMESTAMP - INTERVAL '1' DAY,
   CURRENT_TIMESTAMP - INTERVAL '1' DAY, CURRENT_TIMESTAMP - INTERVAL '1' DAY),
  (2, 2, 2, 'Main Rd & Bolton', -26.2048, 28.0500, 'Main Rd & Corlett', -26.2062, 28.0600,
   3.30, 51.25, 7.69, 43.56, 'WALLET', 'COMPLETED',
   CURRENT_TIMESTAMP - INTERVAL '1' DAY, CURRENT_TIMESTAMP - INTERVAL '1' DAY, CURRENT_TIMESTAMP - INTERVAL '1' DAY,
   CURRENT_TIMESTAMP - INTERVAL '1' DAY, CURRENT_TIMESTAMP - INTERVAL '1' DAY),
  (1, 3, 3, 'Main Rd & Jan Smuts', -26.2041, 28.0460, 'Main Rd & William Nicol', -26.2070, 28.0660,
   6.70, 93.75, 18.75, 75.00, 'CASH', 'COMPLETED',
   CURRENT_TIMESTAMP - INTERVAL '2' DAY, CURRENT_TIMESTAMP - INTERVAL '2' DAY, CURRENT_TIMESTAMP - INTERVAL '2' DAY,
   CURRENT_TIMESTAMP - INTERVAL '2' DAY, CURRENT_TIMESTAMP - INTERVAL '2' DAY),
  (2, 1, 1, 'Main Rd & Oxford', -26.2036, 28.0420, 'Main Rd & Bolton', -26.2048, 28.0500,
   2.90, 46.25, 6.94, 39.31, 'CASH', 'COMPLETED',
   CURRENT_TIMESTAMP - INTERVAL '2' DAY, CURRENT_TIMESTAMP - INTERVAL '2' DAY, CURRENT_TIMESTAMP - INTERVAL '2' DAY,
   CURRENT_TIMESTAMP - INTERVAL '2' DAY, CURRENT_TIMESTAMP - INTERVAL '2' DAY);

INSERT INTO payment (trip_id, method, status, amount, discount_amount, paid_at, reference, created_at, updated_at)
SELECT id, payment_method, 'PAID', amount_due, discount_amount, completed_at,
       CASE WHEN payment_method = 'WALLET' THEN 'WALLET-' || id ELSE 'CASH-' || id END,
       CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM trip;

INSERT INTO wallet_transaction (passenger_id, type, amount, balance_after, trip_id, description, created_at, updated_at)
VALUES
  (1, 'TOP_UP', 120.00, 120.00, NULL, 'Opening balance', CURRENT_TIMESTAMP - INTERVAL '5' DAY, CURRENT_TIMESTAMP - INTERVAL '5' DAY),
  (2, 'TOP_UP', 62.00, 62.00, NULL, 'Opening balance', CURRENT_TIMESTAMP - INTERVAL '5' DAY, CURRENT_TIMESTAMP - INTERVAL '5' DAY),
  (2, 'TRIP_PAYMENT', -43.56, 18.44, 2, 'Trip #2 to Main Rd & Corlett', CURRENT_TIMESTAMP - INTERVAL '1' DAY, CURRENT_TIMESTAMP - INTERVAL '1' DAY);
