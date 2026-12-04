package io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding;

import org.springframework.jdbc.core.JdbcTemplate;

record ShardLocation(String database, String schema) {

    String table(String tableName) {
        return schema + "." + tableName;
    }

    JdbcTemplate jdbc() {
        return SharedPostgres.database(database);
    }

    int count(String sql, Object... arguments) {
        return jdbc().queryForObject(sql, Integer.class, arguments);
    }

    int engineTables() {
        return count("select count(*) from information_schema.tables where table_schema = ? and table_name like 'act\\_%'", schema);
    }

    int finishedInstances(String businessKey) {
        return count("select count(*) from " + table("act_hi_procinst") + " where business_key_ = ? and end_time_ is not null", businessKey);
    }

    int instances(String businessKey) {
        return count("select count(*) from " + table("act_hi_procinst") + " where business_key_ = ?", businessKey);
    }

    int successfulJobs(String businessKey) {
        return count("select count(*) from " + table("act_hi_job_log") + " log join " + table("act_hi_procinst")
                + " instance on instance.proc_inst_id_ = log.process_instance_id_"
                + " where instance.business_key_ = ? and log.job_state_ = 2", businessKey);
    }

    int openJobs() {
        return count("select count(*) from " + table("act_ru_job"));
    }

    int deployments() {
        return count("select count(*) from " + table("act_re_procdef") + " where key_ = 'bikeLeasingProcess'");
    }
}
