-- The process instance starts only after the payment is stored. It is found by its business ID, the payment ID.
ALTER TABLE payments DROP COLUMN process_instance_key;
