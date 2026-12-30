--liquibase formatted sql
--changeset mkh_alez:init-prices-table
CREATE TABLE prices (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    symbol VARCHAR(32) NOT NULL,
    price NUMERIC(38, 18) NOT NULL,
    fetched_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT prices_symbol_not_blank CHECK (length(trim(symbol)) > 0),
    CONSTRAINT prices_price_positive CHECK (price > 0),
    CONSTRAINT prices_symbol_fetched_at_unique UNIQUE (symbol, fetched_at)
);
