-- UNKNOWN/INVALID_FORMAT scan rows may not match any equipment in the audit scope.
ALTER TABLE audit_session_scans
    ALTER COLUMN equipment_id DROP NOT NULL;

COMMENT ON COLUMN audit_session_scans.equipment_id
    IS 'Nullable: UNKNOWN/INVALID_FORMAT scans may not match any equipment';
