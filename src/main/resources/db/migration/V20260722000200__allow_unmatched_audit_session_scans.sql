-- Allow invalid/unknown scan rows to be logged without matching an audit item.
ALTER TABLE audit_session_scans
    ALTER COLUMN audit_session_item_id DROP NOT NULL;

COMMENT ON COLUMN audit_session_scans.audit_session_item_id
    IS 'Nullable: UNKNOWN/INVALID_FORMAT scans may not match any audit item';
