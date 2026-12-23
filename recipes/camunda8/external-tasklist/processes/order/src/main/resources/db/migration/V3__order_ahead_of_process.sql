-- The order changes before its process does. READY_TO_SHIP: "Prepare delivery" is done, but the process has not shipped the order yet.
ALTER TABLE orders DROP CONSTRAINT orders_status_check;
ALTER TABLE orders ADD CONSTRAINT orders_status_check
    CHECK (status IN ('CHECKING', 'CANCELED', 'DECLINED', 'AWAITING_PAYMENT', 'PREPARING', 'READY_TO_SHIP', 'SHIPPED', 'NOT_PAID'));

-- The process instance starts only after the order is stored. It is found by its business ID, the order number.
ALTER TABLE orders DROP COLUMN process_instance_key;
