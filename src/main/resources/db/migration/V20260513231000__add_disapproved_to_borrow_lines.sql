-- Admin có thể từ chối từng dòng thiết bị trong đơn mượn.
-- Logic cuối:
--   Tất cả dòng đã có quyết định (confirmed hoặc disapproved) AND ít nhất 1 confirmed → APPROVED
--   Tất cả dòng đều disapproved → REJECTED
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS disapproved_by_admin BOOLEAN NOT NULL DEFAULT FALSE;
