-- The tables of the three route modules. The engine creates its own tables in the same database.
CREATE TABLE IF NOT EXISTS identity_verifications (
    request_id     VARCHAR(64) PRIMARY KEY,
    application_id VARCHAR(255) NOT NULL,
    result         VARCHAR(16)  NOT NULL
);

CREATE TABLE IF NOT EXISTS credit_checks (
    request_id     VARCHAR(64) PRIMARY KEY,
    application_id VARCHAR(255) NOT NULL,
    outcome        VARCHAR(16)
);

CREATE TABLE IF NOT EXISTS contract_documents (
    request_id     VARCHAR(64) PRIMARY KEY,
    application_id VARCHAR(255) NOT NULL,
    document_id    VARCHAR(512) NOT NULL
);
