CREATE TABLE orders (
    id             UUID           PRIMARY KEY,
    sku            VARCHAR(40)    NOT NULL,
    quantity       INT            NOT NULL,
    unit_price     NUMERIC(12, 2) NOT NULL,
    total          NUMERIC(12, 2) NOT NULL,
    customer_email VARCHAR(254)   NOT NULL,
    status         VARCHAR(20)    NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_orders_created_at ON orders (created_at);
