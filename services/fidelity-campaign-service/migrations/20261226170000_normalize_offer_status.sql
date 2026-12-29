DO $$
DECLARE
    status_constraint RECORD;
BEGIN
    FOR status_constraint IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = 'offre'::regclass
          AND contype = 'c'
          AND pg_get_constraintdef(oid) ~* '\m(BROUILLON|SUSPENDUE|EXPIREE)\M'
    LOOP
        EXECUTE format('ALTER TABLE offre DROP CONSTRAINT %I', status_constraint.conname);
    END LOOP;
END $$;

UPDATE offre
SET statut = CASE
    WHEN UPPER(statut) = 'ACTIVE' THEN 'ACTIVE'
    ELSE 'INACTIVE'
END
WHERE statut IS DISTINCT FROM CASE
    WHEN UPPER(statut) = 'ACTIVE' THEN 'ACTIVE'
    ELSE 'INACTIVE'
END;

ALTER TABLE offre
    ALTER COLUMN statut SET DEFAULT 'INACTIVE';

ALTER TABLE offre
    ADD CONSTRAINT offre_statut_active_inactive_check
    CHECK (statut IN ('ACTIVE', 'INACTIVE'));
