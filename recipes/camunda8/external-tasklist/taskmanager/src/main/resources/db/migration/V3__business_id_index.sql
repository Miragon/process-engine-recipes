-- The tasklist looks up the first task of a process it just started by the business ID: the process may not run yet.
DROP INDEX user_task_process_instance;
CREATE INDEX user_task_business_id ON user_task (business_id);
