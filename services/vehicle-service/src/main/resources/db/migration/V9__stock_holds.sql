CREATE TABLE catalogue.stock_holds (
    reservation_id uuid PRIMARY KEY,
    instance_id uuid NOT NULL,
    state text NOT NULL CHECK (state IN ('HELD','RELEASED','CONFIRMED')),
    updated_at timestamptz NOT NULL DEFAULT now()
);
-- Keep terminal receipts even if the instance is later archived.
CREATE UNIQUE INDEX one_active_hold ON catalogue.stock_holds(instance_id) WHERE state='HELD';

CREATE FUNCTION catalogue.guard_stock_hold() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT FROM catalogue.stock_holds WHERE instance_id=OLD.id AND state='HELD') THEN
        RAISE EXCEPTION 'Active stock hold' USING ERRCODE='23514';
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER guard_stock_hold BEFORE DELETE OR UPDATE OF statut, concession_id, modele_id, vin
ON catalogue.exemplaires_vehicules FOR EACH ROW EXECUTE FUNCTION catalogue.guard_stock_hold();
