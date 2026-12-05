CREATE TABLE products (
    sku           VARCHAR(40)    PRIMARY KEY,
    name          VARCHAR(200)   NOT NULL,
    price         NUMERIC(12, 2) NOT NULL,
    available_qty INT            NOT NULL,
    -- last line of defence: the database itself refuses negative stock
    CONSTRAINT chk_stock_not_negative CHECK (available_qty >= 0)
);
