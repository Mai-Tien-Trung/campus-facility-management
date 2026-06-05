CREATE SEQUENCE IF NOT EXISTS admin_notifications_id_seq;

CREATE TABLE IF NOT EXISTS admin_notifications
(
    id         INTEGER                  NOT NULL DEFAULT nextval('admin_notifications_id_seq'::regclass),
    user_id    UUID,
    title      VARCHAR(255),
    vcontent   VARCHAR(255),
    is_read    BOOLEAN                  NOT NULL DEFAULT false,
    end_date   TIMESTAMP WITH TIME ZONE,
    created_by UUID,
    CONSTRAINT pk_admin_notifications PRIMARY KEY (id),
    CONSTRAINT fk_admin_notifications_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_admin_notifications_created_by FOREIGN KEY (created_by) REFERENCES users (id)
);
