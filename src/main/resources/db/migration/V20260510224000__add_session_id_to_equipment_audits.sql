-- ============================================================
-- V20260510224000: Add session_id to equipment_audits
-- Liên kết phiếu điều chỉnh với phiếu kiểm kê định kỳ.
-- - Kiểm kê đột xuất (popup cũ): session_id = NULL
-- - Kiểm kê định kỳ: session_id = <id phiếu AuditSession>
-- ============================================================

ALTER TABLE equipment_audits
    ADD COLUMN session_id UUID;

ALTER TABLE equipment_audits
    ADD CONSTRAINT fk_audit_session
        FOREIGN KEY (session_id) REFERENCES audit_sessions(id)
        ON DELETE SET NULL ON UPDATE CASCADE;

CREATE INDEX idx_ea_session ON equipment_audits(session_id)
    WHERE session_id IS NOT NULL;

COMMENT ON COLUMN equipment_audits.session_id IS
    'FK → audit_sessions; NULL nếu tạo qua kiểm kê đột xuất (POST /audits), NOT NULL nếu từ phiếu định kỳ (POST /audit-sessions/{id}/complete)';
