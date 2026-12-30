CREATE TABLE catalogue.stock_low_outbox (
    event_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    stock_id uuid NOT NULL,
    transaction_id xid8 NOT NULL DEFAULT pg_current_xact_id(),
    model_id uuid NOT NULL,
    dealership_id uuid NOT NULL,
    quantity integer NOT NULL CHECK (quantity >= 0),
    occurred_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    attempts integer NOT NULL DEFAULT 0,
    next_attempt timestamptz DEFAULT now(),
    published_at timestamptz,
    UNIQUE (stock_id, transaction_id)
);

CREATE INDEX stock_low_pending ON catalogue.stock_low_outbox(next_attempt)
    WHERE published_at IS NULL AND next_attempt IS NOT NULL;

-- Capture the final quantity, not an intermediate flush inside a transfer.
CREATE FUNCTION catalogue.enqueue_low_stock() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO catalogue.stock_low_outbox (stock_id,model_id,dealership_id,quantity)
    SELECT id,modele_id,concession_id,quantite_disponible FROM catalogue.stocks
    WHERE id=NEW.id AND quantite_disponible <= seuil_alerte
    ON CONFLICT (stock_id, transaction_id) DO NOTHING;
    RETURN NULL;
END $$;

CREATE CONSTRAINT TRIGGER stock_low_crossing
AFTER UPDATE ON catalogue.stocks
DEFERRABLE INITIALLY DEFERRED FOR EACH ROW
WHEN (OLD.quantite_disponible > OLD.seuil_alerte AND NEW.quantite_disponible <= NEW.seuil_alerte)
EXECUTE FUNCTION catalogue.enqueue_low_stock();
