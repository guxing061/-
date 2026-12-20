-- Indexes for the scheduled unpaid-order scan and the report queries.
CREATE INDEX idx_order_status_created ON orders (status, create_time);
CREATE INDEX idx_order_status_pay_time ON orders (status, pay_time);
CREATE INDEX idx_payment_status_pay_time ON payment (status, pay_time);

