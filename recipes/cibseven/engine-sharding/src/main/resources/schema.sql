create table if not exists leasing_application (
    id            varchar(64)  primary key,
    customer_name varchar(255) not null,
    region        varchar(16)  not null
);
