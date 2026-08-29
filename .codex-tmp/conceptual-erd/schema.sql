-- DROP SCHEMA public;

CREATE SCHEMA public AUTHORIZATION postgres;

-- DROP TYPE public.gbtreekey16;

CREATE TYPE public.gbtreekey16 (
	INPUT = gbtreekey16_in,
	OUTPUT = gbtreekey16_out,
	INTERNALLENGTH = 16,
	ALIGNMENT = 4,
	STORAGE = plain,
	CATEGORY = U,
	DELIMITER = ',');

-- DROP TYPE public.gbtreekey2;

CREATE TYPE public.gbtreekey2 (
	INPUT = gbtreekey2_in,
	OUTPUT = gbtreekey2_out,
	INTERNALLENGTH = 2,
	ALIGNMENT = 4,
	STORAGE = plain,
	CATEGORY = U,
	DELIMITER = ',');

-- DROP TYPE public.gbtreekey32;

CREATE TYPE public.gbtreekey32 (
	INPUT = gbtreekey32_in,
	OUTPUT = gbtreekey32_out,
	INTERNALLENGTH = 32,
	ALIGNMENT = 4,
	STORAGE = plain,
	CATEGORY = U,
	DELIMITER = ',');

-- DROP TYPE public.gbtreekey4;

CREATE TYPE public.gbtreekey4 (
	INPUT = gbtreekey4_in,
	OUTPUT = gbtreekey4_out,
	INTERNALLENGTH = 4,
	ALIGNMENT = 4,
	STORAGE = plain,
	CATEGORY = U,
	DELIMITER = ',');

-- DROP TYPE public.gbtreekey8;

CREATE TYPE public.gbtreekey8 (
	INPUT = gbtreekey8_in,
	OUTPUT = gbtreekey8_out,
	INTERNALLENGTH = 8,
	ALIGNMENT = 4,
	STORAGE = plain,
	CATEGORY = U,
	DELIMITER = ',');

-- DROP TYPE public.gbtreekey_var;

CREATE TYPE public.gbtreekey_var (
	INPUT = gbtreekey_var_in,
	OUTPUT = gbtreekey_var_out,
	ALIGNMENT = 4,
	STORAGE = any,
	CATEGORY = U,
	DELIMITER = ',');

-- DROP SEQUENCE public.admin_notifications_id_seq;

CREATE SEQUENCE public.admin_notifications_id_seq
	INCREMENT BY 1
	MINVALUE 1
	MAXVALUE 9223372036854775807
	START 1
	CACHE 1
	NO CYCLE;
-- DROP SEQUENCE public.venue_bookings_id_seq;

CREATE SEQUENCE public.venue_bookings_id_seq
	INCREMENT BY 1
	MINVALUE 1
	MAXVALUE 2147483647
	START 1
	CACHE 1
	NO CYCLE;
-- DROP SEQUENCE public.venue_images_id_seq;

CREATE SEQUENCE public.venue_images_id_seq
	INCREMENT BY 1
	MINVALUE 1
	MAXVALUE 9223372036854775807
	START 1
	CACHE 1
	NO CYCLE;
-- DROP SEQUENCE public.venues_id_seq;

CREATE SEQUENCE public.venues_id_seq
	INCREMENT BY 1
	MINVALUE 1
	MAXVALUE 2147483647
	START 1
	CACHE 1
	NO CYCLE;-- public.email_logs definition

-- Drop table

-- DROP TABLE public.email_logs;

CREATE TABLE public.email_logs (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	recipient varchar(150) NOT NULL,
	subject varchar(255) NOT NULL,
	ref_id uuid NULL,
	ref_type varchar(10) NULL,
	status varchar(10) DEFAULT 'pending'::character varying NOT NULL,
	error_msg text NULL,
	sent_at timestamptz NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT email_logs_pkey PRIMARY KEY (id),
	CONSTRAINT email_logs_ref_type_check CHECK (((ref_type)::text = ANY ((ARRAY['borrow'::character varying, 'auth'::character varying])::text[]))),
	CONSTRAINT email_logs_status_check CHECK (((status)::text = ANY ((ARRAY['pending'::character varying, 'sent'::character varying, 'failed'::character varying])::text[])))
);
CREATE INDEX idx_email_logs_failed ON public.email_logs USING btree (status, created_at) WHERE ((status)::text = 'failed'::text);


-- public.equipment_brands definition

-- Drop table

-- DROP TABLE public.equipment_brands;

CREATE TABLE public.equipment_brands (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	"name" varchar(100) NOT NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT equipment_brands_name_key UNIQUE (name),
	CONSTRAINT equipment_brands_pkey PRIMARY KEY (id)
);

-- Table Triggers

create trigger set_updated_at_equipment_brands before
update
    on
    public.equipment_brands for each row execute function trigger_set_updated_at();


-- public.equipment_categories definition

-- Drop table

-- DROP TABLE public.equipment_categories;

CREATE TABLE public.equipment_categories (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	"name" varchar(100) NOT NULL,
	description text NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	image_url text NULL,
	CONSTRAINT equipment_categories_name_key UNIQUE (name),
	CONSTRAINT equipment_categories_pkey PRIMARY KEY (id)
);

-- Table Triggers

create trigger set_updated_at_equipment_categories before
update
    on
    public.equipment_categories for each row execute function trigger_set_updated_at();


-- public.flyway_schema_history definition

-- Drop table

-- DROP TABLE public.flyway_schema_history;

CREATE TABLE public.flyway_schema_history (
	installed_rank int4 NOT NULL,
	"version" varchar(50) NULL,
	description varchar(200) NOT NULL,
	"type" varchar(20) NOT NULL,
	script varchar(1000) NOT NULL,
	checksum int4 NULL,
	installed_by varchar(100) NOT NULL,
	installed_on timestamp DEFAULT now() NOT NULL,
	execution_time int4 NOT NULL,
	success bool NOT NULL,
	CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank)
);
CREATE INDEX flyway_schema_history_s_idx ON public.flyway_schema_history USING btree (success);


-- public.users definition

-- Drop table

-- DROP TABLE public.users;

CREATE TABLE public.users (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	full_name varchar(100) NULL,
	email varchar(150) NOT NULL,
	password_hash varchar(255) NOT NULL,
	"role" varchar(10) DEFAULT 'user'::character varying NOT NULL,
	avatar_url text NULL,
	is_active bool DEFAULT true NOT NULL,
	must_change_password bool DEFAULT true NOT NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	credibility_tokens int4 DEFAULT 100 NOT NULL,
	phone_number varchar(30) NULL,
	CONSTRAINT users_email_key UNIQUE (email),
	CONSTRAINT users_pkey PRIMARY KEY (id),
	CONSTRAINT users_role_check CHECK (((role)::text = ANY ((ARRAY['user'::character varying, 'admin'::character varying])::text[])))
);

-- Table Triggers

create trigger set_updated_at_users before
update
    on
    public.users for each row execute function trigger_set_updated_at();


-- public.venues definition

-- Drop table

-- DROP TABLE public.venues;

CREATE TABLE public.venues (
	id serial4 NOT NULL,
	"name" varchar(255) NOT NULL,
	capacity int4 NULL,
	"location" varchar(255) NULL,
	description text NULL,
	status varchar(50) NULL,
	qr_code_url varchar(255) NULL,
	panorama_image_url varchar(1000) NULL,
	CONSTRAINT venues_pkey PRIMARY KEY (id)
);
CREATE INDEX idx_venues_status ON public.venues USING btree (status);


-- public.admin_notifications definition

-- Drop table

-- DROP TABLE public.admin_notifications;

CREATE TABLE public.admin_notifications (
	id serial4 NOT NULL,
	user_id uuid NULL,
	title varchar(255) NULL,
	vcontent varchar(255) NULL,
	is_read bool DEFAULT false NOT NULL,
	end_date timestamptz NULL,
	created_by uuid NULL,
	CONSTRAINT pk_admin_notifications PRIMARY KEY (id),
	CONSTRAINT fk_admin_notifications_created_by FOREIGN KEY (created_by) REFERENCES public.users(id),
	CONSTRAINT fk_admin_notifications_user FOREIGN KEY (user_id) REFERENCES public.users(id)
);


-- public.audit_sessions definition

-- Drop table

-- DROP TABLE public.audit_sessions;

CREATE TABLE public.audit_sessions (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	"name" varchar(255) NOT NULL,
	notes text NULL,
	"scope" varchar(20) NOT NULL,
	status varchar(20) DEFAULT 'IN_PROGRESS'::character varying NOT NULL,
	created_by uuid NOT NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	completed_at timestamptz NULL,
	cancelled_at timestamptz NULL,
	cancelled_by uuid NULL,
	CONSTRAINT audit_sessions_pkey PRIMARY KEY (id),
	CONSTRAINT audit_sessions_scope_check CHECK (((scope)::text = ANY ((ARRAY['ALL'::character varying, 'BY_SERIAL'::character varying, 'BY_QUANTITY'::character varying])::text[]))),
	CONSTRAINT audit_sessions_status_check CHECK (((status)::text = ANY ((ARRAY['IN_PROGRESS'::character varying, 'COMPLETED'::character varying, 'CANCELLED'::character varying])::text[]))),
	CONSTRAINT fk_audit_session_cancelled_by FOREIGN KEY (cancelled_by) REFERENCES public.users(id) ON DELETE SET NULL ON UPDATE CASCADE,
	CONSTRAINT fk_audit_session_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE RESTRICT ON UPDATE CASCADE
);


-- public.borrow_requests definition

-- Drop table

-- DROP TABLE public.borrow_requests;

CREATE TABLE public.borrow_requests (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	user_id uuid NOT NULL,
	event_name varchar(200) NOT NULL,
	borrow_date timestamptz NOT NULL,
	expected_return_date timestamptz NOT NULL,
	actual_return_date timestamptz NULL,
	user_note text NULL,
	status varchar(15) DEFAULT 'PENDING'::character varying NOT NULL,
	admin_note text NULL,
	approved_by uuid NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	deleted_at timestamptz NULL,
	reject_reason text NULL,
	event_location varchar(300) NULL,
	is_urgent bool DEFAULT false NOT NULL,
	overdue_at timestamptz NULL,
	CONSTRAINT borrow_requests_pkey PRIMARY KEY (id),
	CONSTRAINT borrow_requests_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying, 'BORROWED'::character varying, 'NOT_COLLECTED'::character varying, 'OVERDUE'::character varying, 'RETURNING'::character varying, 'RETURNED'::character varying, 'CANCELLED'::character varying])::text[]))),
	CONSTRAINT chk_return_date CHECK ((expected_return_date > borrow_date)),
	CONSTRAINT fk_borrow_admin FOREIGN KEY (approved_by) REFERENCES public.users(id) ON DELETE SET NULL ON UPDATE CASCADE,
	CONSTRAINT fk_borrow_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE RESTRICT ON UPDATE CASCADE
);
CREATE INDEX idx_borrow_requests_lifecycle ON public.borrow_requests USING btree (borrow_date, status) WHERE (deleted_at IS NULL);

-- Table Triggers

create trigger set_updated_at_borrow_requests before
update
    on
    public.borrow_requests for each row execute function trigger_set_updated_at();


-- public.borrower_incidents definition

-- Drop table

-- DROP TABLE public.borrower_incidents;

CREATE TABLE public.borrower_incidents (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	user_id uuid NOT NULL,
	borrow_request_id uuid NOT NULL,
	borrow_request_detail_id uuid NULL,
	equipment_id uuid NULL,
	sku_id uuid NULL,
	"type" varchar(20) NOT NULL,
	quantity int4 DEFAULT 1 NOT NULL,
	description text NULL,
	occurred_at timestamptz NOT NULL,
	created_by uuid NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT borrower_incidents_pkey PRIMARY KEY (id),
	CONSTRAINT borrower_incidents_quantity_check CHECK ((quantity >= 0)),
	CONSTRAINT borrower_incidents_type_check CHECK (((type)::text = ANY ((ARRAY['NOT_COLLECTED'::character varying, 'OVERDUE'::character varying, 'DAMAGED'::character varying, 'LOST'::character varying])::text[]))),
	CONSTRAINT borrower_incidents_borrow_request_id_fkey FOREIGN KEY (borrow_request_id) REFERENCES public.borrow_requests(id),
	CONSTRAINT borrower_incidents_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id)
);
CREATE INDEX idx_borrower_incidents_borrow_request ON public.borrower_incidents USING btree (borrow_request_id);
CREATE INDEX idx_borrower_incidents_occurred_at ON public.borrower_incidents USING btree (occurred_at DESC);
CREATE INDEX idx_borrower_incidents_type ON public.borrower_incidents USING btree (type);
CREATE INDEX idx_borrower_incidents_user_id ON public.borrower_incidents USING btree (user_id);
CREATE UNIQUE INDEX uq_borrower_incidents_not_collected ON public.borrower_incidents USING btree (borrow_request_id) WHERE ((type)::text = 'NOT_COLLECTED'::text);
CREATE UNIQUE INDEX uq_borrower_incidents_overdue ON public.borrower_incidents USING btree (borrow_request_id) WHERE ((type)::text = 'OVERDUE'::text);
CREATE UNIQUE INDEX uq_borrower_incidents_sku_damaged ON public.borrower_incidents USING btree (borrow_request_detail_id, sku_id) WHERE (((type)::text = 'DAMAGED'::text) AND (sku_id IS NOT NULL));
CREATE UNIQUE INDEX uq_borrower_incidents_sku_lost ON public.borrower_incidents USING btree (borrow_request_detail_id, sku_id) WHERE (((type)::text = 'LOST'::text) AND (sku_id IS NOT NULL));


-- public.equipment definition

-- Drop table

-- DROP TABLE public.equipment;

CREATE TABLE public.equipment (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	"name" varchar(150) NOT NULL,
	description text NULL,
	image_url text NULL,
	total_quantity int4 DEFAULT 0 NOT NULL,
	available_quantity int4 DEFAULT 0 NOT NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	management_type varchar(15) DEFAULT 'by_serial'::character varying NOT NULL,
	category_id uuid NULL,
	brand_id uuid NULL,
	deleted_at timestamptz NULL,
	for_sale_quantity int4 DEFAULT 0 NOT NULL,
	CONSTRAINT chk_equipment_qty CHECK (((available_quantity >= 0) AND (total_quantity >= 0) AND (available_quantity <= total_quantity))),
	CONSTRAINT equipment_for_sale_quantity_nonneg CHECK ((for_sale_quantity >= 0)),
	CONSTRAINT equipment_management_type_check CHECK (((management_type)::text = ANY ((ARRAY['BY_SERIAL'::character varying, 'BY_QUANTITY'::character varying])::text[]))),
	CONSTRAINT equipment_pkey PRIMARY KEY (id),
	CONSTRAINT equipment_qty_balance CHECK ((total_quantity >= (available_quantity + for_sale_quantity))),
	CONSTRAINT fk_equipment_brand FOREIGN KEY (brand_id) REFERENCES public.equipment_brands(id) ON DELETE SET NULL ON UPDATE CASCADE,
	CONSTRAINT fk_equipment_category FOREIGN KEY (category_id) REFERENCES public.equipment_categories(id) ON DELETE SET NULL ON UPDATE CASCADE
);

-- Table Triggers

create trigger set_updated_at_equipment before
update
    on
    public.equipment for each row execute function trigger_set_updated_at();


-- public.equipment_audits definition

-- Drop table

-- DROP TABLE public.equipment_audits;

CREATE TABLE public.equipment_audits (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	equipment_id uuid NOT NULL,
	previous_qty int4 NOT NULL,
	new_qty int4 NOT NULL,
	reason text NOT NULL,
	created_by uuid NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	session_id uuid NULL,
	CONSTRAINT equipment_audits_pkey PRIMARY KEY (id),
	CONSTRAINT fk_audit_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL ON UPDATE CASCADE,
	CONSTRAINT fk_audit_equipment FOREIGN KEY (equipment_id) REFERENCES public.equipment(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_audit_session FOREIGN KEY (session_id) REFERENCES public.audit_sessions(id) ON DELETE SET NULL ON UPDATE CASCADE
);
CREATE INDEX idx_ea_session ON public.equipment_audits USING btree (session_id) WHERE (session_id IS NOT NULL);


-- public.equipment_borrow_penalties definition

-- Drop table

-- DROP TABLE public.equipment_borrow_penalties;

CREATE TABLE public.equipment_borrow_penalties (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	created_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	updated_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	deleted_at timestamptz NULL,
	user_id uuid NOT NULL,
	borrow_request_id uuid NULL,
	tokens_deducted int4 NOT NULL,
	reason varchar(500) NOT NULL,
	expires_at timestamptz NOT NULL,
	is_restored bool DEFAULT false NOT NULL,
	restored_at timestamptz NULL,
	CONSTRAINT equipment_borrow_penalties_pkey PRIMARY KEY (id),
	CONSTRAINT equipment_borrow_penalties_borrow_request_id_fkey FOREIGN KEY (borrow_request_id) REFERENCES public.borrow_requests(id),
	CONSTRAINT equipment_borrow_penalties_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id)
);
CREATE INDEX idx_equipment_borrow_penalties_borrow_request_id ON public.equipment_borrow_penalties USING btree (borrow_request_id);
CREATE INDEX idx_equipment_borrow_penalties_expires_at ON public.equipment_borrow_penalties USING btree (expires_at) WHERE (is_restored = false);
CREATE INDEX idx_equipment_borrow_penalties_user_id ON public.equipment_borrow_penalties USING btree (user_id);


-- public.import_batches definition

-- Drop table

-- DROP TABLE public.import_batches;

CREATE TABLE public.import_batches (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	equipment_id uuid NOT NULL,
	batch_code varchar(50) NOT NULL,
	quantity int4 NOT NULL,
	warranty_expires_at timestamptz NULL,
	supplier varchar(200) NULL,
	note text NULL,
	imported_by uuid NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	warranty_started_at timestamptz NULL,
	contract_number varchar(100) NULL,
	usable_quantity int4 NOT NULL,
	lost_quantity int4 DEFAULT 0 NOT NULL,
	CONSTRAINT chk_import_batches_phase1_quantities CHECK (((quantity >= 0) AND (usable_quantity >= 0) AND (lost_quantity >= 0) AND ((usable_quantity + lost_quantity) <= quantity))),
	CONSTRAINT import_batches_pkey PRIMARY KEY (id),
	CONSTRAINT import_batches_equipment_id_fkey FOREIGN KEY (equipment_id) REFERENCES public.equipment(id) ON DELETE CASCADE,
	CONSTRAINT import_batches_imported_by_fkey FOREIGN KEY (imported_by) REFERENCES public.users(id) ON DELETE SET NULL
);
CREATE INDEX idx_import_batches_equipment_warranty ON public.import_batches USING btree (equipment_id, warranty_expires_at);
CREATE INDEX idx_import_batches_warranty_expires ON public.import_batches USING btree (warranty_expires_at);


-- public.notifications definition

-- Drop table

-- DROP TABLE public.notifications;

CREATE TABLE public.notifications (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	user_id uuid NOT NULL,
	"type" varchar(50) NOT NULL,
	title varchar(200) NOT NULL,
	body text NULL,
	ref_id uuid NULL,
	ref_type varchar(10) NULL,
	is_read bool DEFAULT false NOT NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT notifications_pkey PRIMARY KEY (id),
	CONSTRAINT notifications_ref_type_check CHECK (((ref_type)::text = 'borrow'::text)),
	CONSTRAINT notifications_type_check CHECK (((type)::text = ANY ((ARRAY['new_borrow'::character varying, 'approved'::character varying, 'rejected'::character varying, 'pending_verify'::character varying, 'returned'::character varying, 'NEW_BORROW_REQUEST'::character varying, 'BORROW_RETURNING'::character varying, 'BORROW_CANCELLED'::character varying, 'STALE_PENDING_REMINDER'::character varying, 'BORROW_APPROVED'::character varying, 'BORROW_REJECTED'::character varying, 'BORROW_HANDOVER'::character varying, 'BORROW_NOT_COLLECTED'::character varying, 'RETURN_CONFIRMED'::character varying, 'PICKUP_REMINDER'::character varying, 'BORROW_EXTENSION_APPROVED'::character varying, 'BORROW_EXTENSION_REJECTED'::character varying, 'EXTENSION_CONFLICT'::character varying, 'RETURN_DEADLINE_REMINDER'::character varying, 'BORROW_OVERDUE'::character varying, 'HANDOVER_REQUESTED'::character varying, 'HANDOVER_ACCEPTED'::character varying, 'HANDOVER_REJECTED'::character varying])::text[]))),
	CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE INDEX idx_notif_unread ON public.notifications USING btree (user_id, is_read) WHERE (is_read = false);


-- public.password_reset_tokens definition

-- Drop table

-- DROP TABLE public.password_reset_tokens;

CREATE TABLE public.password_reset_tokens (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	user_id uuid NOT NULL,
	"token" varchar(255) NOT NULL,
	expired_at timestamptz NOT NULL,
	used_at timestamptz NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT password_reset_tokens_pkey PRIMARY KEY (id),
	CONSTRAINT password_reset_tokens_token_key UNIQUE (token),
	CONSTRAINT fk_reset_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE INDEX idx_reset_token ON public.password_reset_tokens USING btree (token) WHERE (used_at IS NULL);


-- public.refresh_tokens definition

-- Drop table

-- DROP TABLE public.refresh_tokens;

CREATE TABLE public.refresh_tokens (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	user_id uuid NOT NULL,
	"token" varchar(512) NOT NULL,
	expired_at timestamptz NOT NULL,
	revoked_at timestamptz NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT refresh_tokens_pkey PRIMARY KEY (id),
	CONSTRAINT refresh_tokens_token_key UNIQUE (token),
	CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE INDEX idx_refresh_token ON public.refresh_tokens USING btree (token) WHERE (revoked_at IS NULL);


-- public.repair_tickets definition

-- Drop table

-- DROP TABLE public.repair_tickets;

CREATE TABLE public.repair_tickets (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	ticket_code varchar(40) NOT NULL,
	title varchar(255) NOT NULL,
	notes text NULL,
	priority varchar(20) DEFAULT 'NORMAL'::character varying NOT NULL,
	"location" varchar(300) NULL,
	expected_start_at timestamptz NULL,
	vendor_type varchar(20) DEFAULT 'INTERNAL'::character varying NOT NULL,
	vendor_name varchar(200) NULL,
	status varchar(20) DEFAULT 'OPEN'::character varying NOT NULL,
	created_by uuid NOT NULL,
	closed_at timestamptz NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	deleted_at timestamptz NULL,
	CONSTRAINT chk_repair_tickets_priority CHECK (((priority)::text = ANY ((ARRAY['LOW'::character varying, 'NORMAL'::character varying, 'HIGH'::character varying])::text[]))),
	CONSTRAINT chk_repair_tickets_vendor_type CHECK (((vendor_type)::text = ANY ((ARRAY['INTERNAL'::character varying, 'EXTERNAL'::character varying])::text[]))),
	CONSTRAINT repair_tickets_pkey PRIMARY KEY (id),
	CONSTRAINT repair_tickets_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'IN_REPAIR'::character varying, 'CLOSED'::character varying])::text[]))),
	CONSTRAINT uq_repair_tickets_ticket_code UNIQUE (ticket_code),
	CONSTRAINT fk_repair_tickets_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE RESTRICT ON UPDATE CASCADE
);
CREATE INDEX idx_repair_tickets_created_at ON public.repair_tickets USING btree (created_at DESC);
CREATE INDEX idx_repair_tickets_created_by ON public.repair_tickets USING btree (created_by);
CREATE INDEX idx_repair_tickets_status ON public.repair_tickets USING btree (status);

-- Table Triggers

create trigger set_updated_at_repair_tickets before
update
    on
    public.repair_tickets for each row execute function trigger_set_updated_at();


-- public.sale_tickets definition

-- Drop table

-- DROP TABLE public.sale_tickets;

CREATE TABLE public.sale_tickets (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	ticket_code varchar(40) NOT NULL,
	title varchar(255) NOT NULL,
	buyer varchar(200) NULL,
	sold_at timestamptz NULL,
	total_sale_price numeric(14, 2) NULL,
	notes text NULL,
	status varchar(20) DEFAULT 'OPEN'::character varying NOT NULL,
	created_by uuid NOT NULL,
	completed_at timestamptz NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	deleted_at timestamptz NULL,
	CONSTRAINT sale_tickets_pkey PRIMARY KEY (id),
	CONSTRAINT sale_tickets_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'COMPLETED'::character varying])::text[]))),
	CONSTRAINT uq_sale_tickets_ticket_code UNIQUE (ticket_code),
	CONSTRAINT fk_sale_tickets_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE RESTRICT ON UPDATE CASCADE
);
CREATE INDEX idx_sale_tickets_created_at ON public.sale_tickets USING btree (created_at DESC);
CREATE INDEX idx_sale_tickets_sold_at ON public.sale_tickets USING btree (sold_at DESC NULLS LAST);
CREATE INDEX idx_sale_tickets_status ON public.sale_tickets USING btree (status);

-- Table Triggers

create trigger set_updated_at_sale_tickets before
update
    on
    public.sale_tickets for each row execute function trigger_set_updated_at();


-- public.user_blacklist definition

-- Drop table

-- DROP TABLE public.user_blacklist;

CREATE TABLE public.user_blacklist (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	created_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	updated_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	deleted_at timestamptz NULL,
	user_id uuid NOT NULL,
	reason varchar(500) NOT NULL,
	blacklisted_by uuid NULL,
	expires_at timestamptz NULL,
	is_permanent bool DEFAULT false NOT NULL,
	CONSTRAINT user_blacklist_pkey PRIMARY KEY (id),
	CONSTRAINT user_blacklist_user_id_key UNIQUE (user_id),
	CONSTRAINT user_blacklist_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id)
);
CREATE INDEX idx_user_blacklist_expires_at ON public.user_blacklist USING btree (expires_at) WHERE (expires_at IS NOT NULL);
CREATE INDEX idx_user_blacklist_user_id ON public.user_blacklist USING btree (user_id);


-- public.venue_bookings definition

-- Drop table

-- DROP TABLE public.venue_bookings;

CREATE TABLE public.venue_bookings (
	id serial4 NOT NULL,
	venue_id int4 NULL,
	user_id uuid NULL,
	start_time timestamptz NULL,
	end_time timestamptz NULL,
	status varchar(50) NULL,
	created_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	check_in_status varchar(50) NULL,
	event_name varchar(255) NULL,
	is_late_check_in bool DEFAULT false NULL,
	late_check_in_minutes int4 DEFAULT 0 NULL,
	is_early_checkout bool DEFAULT false NULL,
	early_checkout_minutes int4 DEFAULT 0 NULL,
	penalty_applied bool DEFAULT false NULL,
	penalty_tokens int4 DEFAULT 0 NULL,
	last_edited_at timestamptz NULL,
	edit_count int4 DEFAULT 0 NULL,
	checkout_type varchar(20) NULL,
	checked_out_at timestamptz NULL,
	checkout_note varchar(500) NULL,
	checked_in_at timestamptz NULL,
	CONSTRAINT chk_venue_bookings_checkout_type CHECK (((checkout_type IS NULL) OR ((checkout_type)::text = ANY ((ARRAY['MANUAL'::character varying, 'AUTO'::character varying])::text[])))),
	CONSTRAINT venue_bookings_pkey PRIMARY KEY (id),
	CONSTRAINT venue_bookings_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE,
	CONSTRAINT venue_bookings_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE CASCADE
);
CREATE INDEX idx_venue_bookings_auto_completion ON public.venue_bookings USING btree (end_time) WHERE (((status)::text = 'CONFIRMED'::text) AND ((check_in_status)::text = 'CHECKED_IN'::text));
CREATE INDEX idx_venue_bookings_event_name ON public.venue_bookings USING btree (event_name);
CREATE INDEX idx_venue_bookings_no_show_check ON public.venue_bookings USING btree (status, end_time, check_in_status) WHERE ((status)::text = 'CONFIRMED'::text);
CREATE INDEX idx_venue_bookings_status ON public.venue_bookings USING btree (status);
CREATE INDEX idx_venue_bookings_user_status ON public.venue_bookings USING btree (user_id, status, created_at DESC);
CREATE INDEX idx_venue_bookings_venue_time ON public.venue_bookings USING btree (venue_id, start_time, end_time);


-- public.venue_images definition

-- Drop table

-- DROP TABLE public.venue_images;

CREATE TABLE public.venue_images (
	id bigserial NOT NULL,
	image_url varchar(255) NOT NULL,
	venue_id int4 NULL,
	CONSTRAINT venue_images_pkey PRIMARY KEY (id),
	CONSTRAINT venue_images_venue_id_fkey FOREIGN KEY (venue_id) REFERENCES public.venues(id) ON DELETE CASCADE
);


-- public.booking_extension_requests definition

-- Drop table

-- DROP TABLE public.booking_extension_requests;

CREATE TABLE public.booking_extension_requests (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	created_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	updated_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	deleted_at timestamptz NULL,
	booking_id int4 NOT NULL,
	user_id uuid NOT NULL,
	new_end_time timestamptz NOT NULL,
	reason varchar(500) NULL,
	status varchar(20) DEFAULT 'PENDING'::character varying NOT NULL,
	original_end_time timestamptz NULL,
	decided_at timestamptz NULL,
	decided_by uuid NULL,
	admin_note varchar(500) NULL,
	CONSTRAINT booking_extension_requests_pkey PRIMARY KEY (id),
	CONSTRAINT chk_booking_extension_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying])::text[]))),
	CONSTRAINT booking_extension_requests_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.venue_bookings(id),
	CONSTRAINT booking_extension_requests_decided_by_fkey FOREIGN KEY (decided_by) REFERENCES public.users(id),
	CONSTRAINT booking_extension_requests_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id)
);
CREATE INDEX idx_booking_extension_booking_id ON public.booking_extension_requests USING btree (booking_id);
CREATE INDEX idx_booking_extension_decided_by ON public.booking_extension_requests USING btree (decided_by) WHERE (decided_by IS NOT NULL);
CREATE INDEX idx_booking_extension_status ON public.booking_extension_requests USING btree (status);
CREATE INDEX idx_booking_extension_user_id ON public.booking_extension_requests USING btree (user_id);


-- public.borrow_email_sent definition

-- Drop table

-- DROP TABLE public.borrow_email_sent;

CREATE TABLE public.borrow_email_sent (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	borrow_request_id uuid NOT NULL,
	email_type varchar(50) NOT NULL,
	recipient_email varchar(150) NOT NULL,
	sent_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT borrow_email_sent_pkey PRIMARY KEY (id),
	CONSTRAINT fk_borrow_email_sent_request FOREIGN KEY (borrow_request_id) REFERENCES public.borrow_requests(id) ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE INDEX idx_borrow_email_sent_request ON public.borrow_email_sent USING btree (borrow_request_id);
CREATE UNIQUE INDEX uq_borrow_email_sent_one_shot ON public.borrow_email_sent USING btree (borrow_request_id, email_type, recipient_email);


-- public.borrow_extension_requests definition

-- Drop table

-- DROP TABLE public.borrow_extension_requests;

CREATE TABLE public.borrow_extension_requests (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	created_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	updated_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	deleted_at timestamptz NULL,
	borrow_request_id uuid NOT NULL,
	user_id uuid NOT NULL,
	original_return_date timestamptz NOT NULL,
	new_return_date timestamptz NOT NULL,
	reason varchar(500) NULL,
	status varchar(20) DEFAULT 'PENDING'::character varying NOT NULL,
	reject_reason varchar(500) NULL,
	decided_at timestamptz NULL,
	decided_by uuid NULL,
	CONSTRAINT borrow_extension_requests_pkey PRIMARY KEY (id),
	CONSTRAINT chk_borrow_extension_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'IN_CONFLICT'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying])::text[]))),
	CONSTRAINT borrow_extension_requests_borrow_request_id_fkey FOREIGN KEY (borrow_request_id) REFERENCES public.borrow_requests(id),
	CONSTRAINT borrow_extension_requests_decided_by_fkey FOREIGN KEY (decided_by) REFERENCES public.users(id),
	CONSTRAINT borrow_extension_requests_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id)
);
CREATE INDEX idx_borrow_extension_borrow_request_id ON public.borrow_extension_requests USING btree (borrow_request_id);
CREATE INDEX idx_borrow_extension_status ON public.borrow_extension_requests USING btree (status);
CREATE INDEX idx_borrow_extension_user_id ON public.borrow_extension_requests USING btree (user_id);
CREATE UNIQUE INDEX uq_borrow_extension_open_per_borrow ON public.borrow_extension_requests USING btree (borrow_request_id) WHERE (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'IN_CONFLICT'::character varying])::text[])) AND (deleted_at IS NULL));


-- public.borrow_inapp_sent definition

-- Drop table

-- DROP TABLE public.borrow_inapp_sent;

CREATE TABLE public.borrow_inapp_sent (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	borrow_request_id uuid NOT NULL,
	notification_type varchar(50) NOT NULL,
	user_id uuid NOT NULL,
	sent_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT borrow_inapp_sent_pkey PRIMARY KEY (id),
	CONSTRAINT fk_borrow_inapp_sent_request FOREIGN KEY (borrow_request_id) REFERENCES public.borrow_requests(id) ON DELETE CASCADE ON UPDATE CASCADE,
	CONSTRAINT fk_borrow_inapp_sent_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE UNIQUE INDEX uq_borrow_inapp_sent ON public.borrow_inapp_sent USING btree (borrow_request_id, notification_type, user_id);


-- public.borrow_request_histories definition

-- Drop table

-- DROP TABLE public.borrow_request_histories;

CREATE TABLE public.borrow_request_histories (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	borrow_request_id uuid NOT NULL,
	"action" varchar(40) NOT NULL,
	from_status varchar(20) NULL,
	to_status varchar(20) NULL,
	actor_id uuid NULL,
	description text NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT borrow_request_histories_pkey PRIMARY KEY (id),
	CONSTRAINT borrow_request_histories_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.users(id) ON DELETE SET NULL,
	CONSTRAINT borrow_request_histories_borrow_request_id_fkey FOREIGN KEY (borrow_request_id) REFERENCES public.borrow_requests(id)
);
CREATE INDEX idx_borrow_request_histories_created_at ON public.borrow_request_histories USING btree (created_at DESC);
CREATE INDEX idx_borrow_request_histories_request_id ON public.borrow_request_histories USING btree (borrow_request_id);


-- public.borrow_request_lines definition

-- Drop table

-- DROP TABLE public.borrow_request_lines;

CREATE TABLE public.borrow_request_lines (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	request_id uuid NOT NULL,
	equipment_id uuid NOT NULL,
	quantity int4 DEFAULT 1 NOT NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	deleted_at timestamptz NULL,
	confirmed_by_admin bool DEFAULT false NOT NULL,
	disapproved_by_admin bool DEFAULT false NOT NULL,
	disapprove_note text NULL,
	return_image_url text NULL,
	return_note text NULL,
	return_condition varchar(15) NULL,
	return_confirmed_by_admin bool DEFAULT false NOT NULL,
	handover_confirmed_by_admin bool DEFAULT false NOT NULL,
	outstanding_quantity int4 DEFAULT 0 NOT NULL,
	return_submitted_at timestamptz NULL,
	original_requested_quantity int4 NULL,
	quantity_reduction_note text NULL,
	lecturer_quantity_breakdown jsonb NULL,
	inventory_deducted bool DEFAULT false NOT NULL,
	deducted_quantity int4 DEFAULT 0 NOT NULL,
	excluded_sku_ids jsonb NULL,
	pickup_location varchar(200) NULL,
	CONSTRAINT borrow_request_lines_pkey PRIMARY KEY (id),
	CONSTRAINT borrow_request_lines_quantity_check CHECK ((quantity >= 0)),
	CONSTRAINT fk_line_equipment FOREIGN KEY (equipment_id) REFERENCES public.equipment(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_line_request FOREIGN KEY (request_id) REFERENCES public.borrow_requests(id) ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE INDEX idx_borrow_request_lines_lifecycle_equipment ON public.borrow_request_lines USING btree (equipment_id) WHERE (deleted_at IS NULL);

-- Table Triggers

create trigger set_updated_at_borrow_request_lines before
update
    on
    public.borrow_request_lines for each row execute function trigger_set_updated_at();


-- public.borrow_return_quantity_breakdown definition

-- Drop table

-- DROP TABLE public.borrow_return_quantity_breakdown;

CREATE TABLE public.borrow_return_quantity_breakdown (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	borrow_request_line_id uuid NOT NULL,
	"condition" varchar(15) NOT NULL,
	quantity int4 NOT NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	is_pending bool DEFAULT false NOT NULL,
	CONSTRAINT borrow_return_quantity_breakdown_condition_check CHECK (((condition)::text = ANY ((ARRAY['GOOD'::character varying, 'DAMAGED'::character varying, 'LOST'::character varying])::text[]))),
	CONSTRAINT borrow_return_quantity_breakdown_pkey PRIMARY KEY (id),
	CONSTRAINT borrow_return_quantity_breakdown_quantity_check CHECK ((quantity > 0)),
	CONSTRAINT fk_qty_breakdown_line FOREIGN KEY (borrow_request_line_id) REFERENCES public.borrow_request_lines(id) ON DELETE CASCADE ON UPDATE CASCADE
);

-- Table Triggers

create trigger set_updated_at_borrow_return_quantity_breakdown before
update
    on
    public.borrow_return_quantity_breakdown for each row execute function trigger_set_updated_at();


-- public.borrow_schedule_conflicts definition

-- Drop table

-- DROP TABLE public.borrow_schedule_conflicts;

CREATE TABLE public.borrow_schedule_conflicts (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	created_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	updated_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	deleted_at timestamptz NULL,
	extension_id uuid NOT NULL,
	equipment_id uuid NOT NULL,
	status varchar(20) DEFAULT 'OPEN'::character varying NOT NULL,
	overlap_start timestamptz NOT NULL,
	overlap_end timestamptz NOT NULL,
	shortage int4 DEFAULT 0 NOT NULL,
	total_demand int4 DEFAULT 0 NOT NULL,
	effective_supply int4 DEFAULT 0 NOT NULL,
	decision_note varchar(500) NULL,
	resolved_by uuid NULL,
	resolved_at timestamptz NULL,
	CONSTRAINT borrow_schedule_conflicts_pkey PRIMARY KEY (id),
	CONSTRAINT chk_borrow_schedule_conflict_status CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'RESOLVED'::character varying])::text[]))),
	CONSTRAINT borrow_schedule_conflicts_equipment_id_fkey FOREIGN KEY (equipment_id) REFERENCES public.equipment(id),
	CONSTRAINT borrow_schedule_conflicts_extension_id_fkey FOREIGN KEY (extension_id) REFERENCES public.borrow_extension_requests(id),
	CONSTRAINT borrow_schedule_conflicts_resolved_by_fkey FOREIGN KEY (resolved_by) REFERENCES public.users(id)
);
CREATE INDEX idx_borrow_schedule_conflict_extension_id ON public.borrow_schedule_conflicts USING btree (extension_id);
CREATE INDEX idx_borrow_schedule_conflict_status ON public.borrow_schedule_conflicts USING btree (status);


-- public.equipment_skus definition

-- Drop table

-- DROP TABLE public.equipment_skus;

CREATE TABLE public.equipment_skus (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	equipment_id uuid NOT NULL,
	sku_code varchar(50) NOT NULL,
	status varchar(15) DEFAULT 'available'::character varying NOT NULL,
	notes text NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	updated_by uuid NULL,
	warranty_expires_at timestamptz NULL,
	batch_id uuid NULL,
	warranty_started_at timestamptz NULL,
	damaged_at timestamptz NULL,
	disposed_at timestamptz NULL,
	CONSTRAINT equipment_skus_pkey PRIMARY KEY (id),
	CONSTRAINT equipment_skus_sku_code_key UNIQUE (sku_code),
	CONSTRAINT equipment_skus_status_check CHECK (((status)::text = ANY ((ARRAY['AVAILABLE'::character varying, 'RESERVED'::character varying, 'BORROWED'::character varying, 'MAINTENANCE'::character varying, 'DAMAGED'::character varying, 'LOST'::character varying, 'DISPOSED'::character varying, 'FOR_SALE'::character varying])::text[]))),
	CONSTRAINT equipment_skus_batch_id_fkey FOREIGN KEY (batch_id) REFERENCES public.import_batches(id) ON DELETE SET NULL,
	CONSTRAINT fk_sku_equipment FOREIGN KEY (equipment_id) REFERENCES public.equipment(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_sku_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON DELETE SET NULL ON UPDATE CASCADE
);
CREATE INDEX idx_equipment_skus_batch_warranty ON public.equipment_skus USING btree (batch_id, warranty_expires_at);
CREATE INDEX idx_equipment_skus_damaged_disposal ON public.equipment_skus USING btree (status, damaged_at) WHERE (((status)::text = 'DAMAGED'::text) AND (damaged_at IS NOT NULL));
CREATE INDEX idx_equipment_skus_sku_code ON public.equipment_skus USING btree (sku_code);
CREATE INDEX idx_equipment_skus_warranty_expires ON public.equipment_skus USING btree (warranty_expires_at);

-- Table Triggers

create trigger set_updated_at_equipment_skus before
update
    on
    public.equipment_skus for each row execute function trigger_set_updated_at();


-- public.repair_ticket_items definition

-- Drop table

-- DROP TABLE public.repair_ticket_items;

CREATE TABLE public.repair_ticket_items (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	ticket_id uuid NOT NULL,
	equipment_id uuid NOT NULL,
	management_type varchar(15) DEFAULT 'BY_SERIAL'::character varying NOT NULL,
	sku_id uuid NULL,
	sku_code varchar(50) NULL,
	quantity int4 DEFAULT 1 NOT NULL,
	line_status varchar(20) DEFAULT 'PENDING'::character varying NOT NULL,
	repair_note text NULL,
	resolved_by uuid NULL,
	resolved_at timestamptz NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT chk_rti_line_shape CHECK (((((management_type)::text = 'BY_SERIAL'::text) AND (sku_id IS NOT NULL) AND (sku_code IS NOT NULL) AND (quantity = 1)) OR (((management_type)::text = 'BY_QUANTITY'::text) AND (sku_id IS NULL) AND (sku_code IS NULL) AND (quantity >= 1)))),
	CONSTRAINT chk_rti_management_type CHECK (((management_type)::text = ANY ((ARRAY['BY_SERIAL'::character varying, 'BY_QUANTITY'::character varying])::text[]))),
	CONSTRAINT repair_ticket_items_line_status_check CHECK (((line_status)::text = ANY ((ARRAY['PENDING'::character varying, 'IN_REPAIR'::character varying, 'REPAIRED'::character varying, 'UNREPAIRABLE'::character varying])::text[]))),
	CONSTRAINT repair_ticket_items_pkey PRIMARY KEY (id),
	CONSTRAINT uq_repair_ticket_items_ticket_sku UNIQUE (ticket_id, sku_id),
	CONSTRAINT fk_rti_equipment FOREIGN KEY (equipment_id) REFERENCES public.equipment(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_rti_resolved_by FOREIGN KEY (resolved_by) REFERENCES public.users(id) ON DELETE SET NULL ON UPDATE CASCADE,
	CONSTRAINT fk_rti_sku FOREIGN KEY (sku_id) REFERENCES public.equipment_skus(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_rti_ticket FOREIGN KEY (ticket_id) REFERENCES public.repair_tickets(id) ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE INDEX idx_repair_ticket_items_resolved ON public.repair_ticket_items USING btree (resolved_at, line_status);
CREATE INDEX idx_rti_equipment ON public.repair_ticket_items USING btree (equipment_id);
CREATE INDEX idx_rti_sku ON public.repair_ticket_items USING btree (sku_id);
CREATE INDEX idx_rti_ticket ON public.repair_ticket_items USING btree (ticket_id);
CREATE UNIQUE INDEX uq_rti_ticket_qty_equipment ON public.repair_ticket_items USING btree (ticket_id, equipment_id) WHERE ((management_type)::text = 'BY_QUANTITY'::text);

-- Table Triggers

create trigger set_updated_at_repair_ticket_items before
update
    on
    public.repair_ticket_items for each row execute function trigger_set_updated_at();


-- public.sale_ticket_items definition

-- Drop table

-- DROP TABLE public.sale_ticket_items;

CREATE TABLE public.sale_ticket_items (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	ticket_id uuid NOT NULL,
	equipment_id uuid NOT NULL,
	management_type varchar(15) NOT NULL,
	sku_id uuid NULL,
	sku_code varchar(50) NULL,
	quantity int4 DEFAULT 1 NOT NULL,
	line_sale_price numeric(14, 2) NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT sale_ticket_items_management_type_check CHECK (((management_type)::text = ANY ((ARRAY['BY_SERIAL'::character varying, 'BY_QUANTITY'::character varying])::text[]))),
	CONSTRAINT sale_ticket_items_pkey PRIMARY KEY (id),
	CONSTRAINT sale_ticket_items_quantity_check CHECK ((quantity >= 1)),
	CONSTRAINT fk_sti_equipment FOREIGN KEY (equipment_id) REFERENCES public.equipment(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_sti_sku FOREIGN KEY (sku_id) REFERENCES public.equipment_skus(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_sti_ticket FOREIGN KEY (ticket_id) REFERENCES public.sale_tickets(id) ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE INDEX idx_sti_equipment ON public.sale_ticket_items USING btree (equipment_id);
CREATE INDEX idx_sti_sku ON public.sale_ticket_items USING btree (sku_id);
CREATE INDEX idx_sti_ticket ON public.sale_ticket_items USING btree (ticket_id);

-- Table Triggers

create trigger set_updated_at_sale_ticket_items before
update
    on
    public.sale_ticket_items for each row execute function trigger_set_updated_at();


-- public.venue_booking_penalties definition

-- Drop table

-- DROP TABLE public.venue_booking_penalties;

CREATE TABLE public.venue_booking_penalties (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	user_id uuid NOT NULL,
	venue_booking_id int4 NULL,
	tokens_deducted int4 NOT NULL,
	reason varchar(500) NOT NULL,
	expires_at timestamp NOT NULL,
	is_restored bool DEFAULT false NOT NULL,
	restored_at timestamp NULL,
	created_at timestamp DEFAULT CURRENT_TIMESTAMP NOT NULL,
	updated_at timestamp DEFAULT CURRENT_TIMESTAMP NOT NULL,
	CONSTRAINT chk_tokens_deducted_positive CHECK ((tokens_deducted > 0)),
	CONSTRAINT venue_booking_penalties_pkey PRIMARY KEY (id),
	CONSTRAINT fk_venue_booking_penalties_user_id FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE,
	CONSTRAINT fk_venue_booking_penalties_venue_booking_id FOREIGN KEY (venue_booking_id) REFERENCES public.venue_bookings(id) ON DELETE SET NULL
);
CREATE INDEX idx_venue_booking_penalties_active ON public.venue_booking_penalties USING btree (user_id, is_restored) WHERE (is_restored = false);


-- public.asset_handover_requests definition

-- Drop table

-- DROP TABLE public.asset_handover_requests;

CREATE TABLE public.asset_handover_requests (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	from_borrow_id uuid NOT NULL,
	to_borrow_id uuid NOT NULL,
	from_detail_id uuid NOT NULL,
	to_detail_id uuid NOT NULL,
	equipment_id uuid NOT NULL,
	management_type varchar(15) NOT NULL,
	transfer_quantity int4 NULL,
	status varchar(15) DEFAULT 'PENDING'::character varying NOT NULL,
	reject_reason text NULL,
	borrower_note text NULL,
	decided_at timestamptz NULL,
	decided_by uuid NULL,
	created_by uuid NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	good_quantity int4 NULL,
	damaged_quantity int4 NULL,
	lost_quantity int4 NULL,
	accepted_good_quantity int4 NULL,
	accepted_damaged_quantity int4 NULL,
	accepted_lost_quantity int4 NULL,
	CONSTRAINT asset_handover_requests_management_type_check CHECK (((management_type)::text = ANY ((ARRAY['BY_SERIAL'::character varying, 'BY_QUANTITY'::character varying])::text[]))),
	CONSTRAINT asset_handover_requests_pkey PRIMARY KEY (id),
	CONSTRAINT asset_handover_requests_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'ACCEPTED'::character varying, 'REJECTED'::character varying, 'CANCELLED'::character varying])::text[]))),
	CONSTRAINT asset_handover_requests_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id),
	CONSTRAINT asset_handover_requests_decided_by_fkey FOREIGN KEY (decided_by) REFERENCES public.users(id),
	CONSTRAINT asset_handover_requests_equipment_id_fkey FOREIGN KEY (equipment_id) REFERENCES public.equipment(id),
	CONSTRAINT asset_handover_requests_from_borrow_id_fkey FOREIGN KEY (from_borrow_id) REFERENCES public.borrow_requests(id),
	CONSTRAINT asset_handover_requests_from_detail_id_fkey FOREIGN KEY (from_detail_id) REFERENCES public.borrow_request_lines(id),
	CONSTRAINT asset_handover_requests_to_borrow_id_fkey FOREIGN KEY (to_borrow_id) REFERENCES public.borrow_requests(id),
	CONSTRAINT asset_handover_requests_to_detail_id_fkey FOREIGN KEY (to_detail_id) REFERENCES public.borrow_request_lines(id)
);
CREATE INDEX idx_handover_equipment ON public.asset_handover_requests USING btree (equipment_id);
CREATE INDEX idx_handover_from_borrow ON public.asset_handover_requests USING btree (from_borrow_id);
CREATE INDEX idx_handover_status ON public.asset_handover_requests USING btree (status);
CREATE INDEX idx_handover_to_borrow ON public.asset_handover_requests USING btree (to_borrow_id);
CREATE UNIQUE INDEX uq_one_active_handover_per_equipment ON public.asset_handover_requests USING btree (from_borrow_id, equipment_id) WHERE ((status)::text = 'PENDING'::text);


-- public.asset_handover_skus definition

-- Drop table

-- DROP TABLE public.asset_handover_skus;

CREATE TABLE public.asset_handover_skus (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	handover_id uuid NOT NULL,
	sku_id uuid NOT NULL,
	sku_code varchar(50) NOT NULL,
	"condition" varchar(10) NULL,
	accepted_condition varchar(10) NULL,
	CONSTRAINT asset_handover_skus_pkey PRIMARY KEY (id),
	CONSTRAINT asset_handover_skus_handover_id_fkey FOREIGN KEY (handover_id) REFERENCES public.asset_handover_requests(id) ON DELETE CASCADE,
	CONSTRAINT asset_handover_skus_sku_id_fkey FOREIGN KEY (sku_id) REFERENCES public.equipment_skus(id)
);
CREATE INDEX idx_handover_skus_handover ON public.asset_handover_skus USING btree (handover_id);
CREATE INDEX idx_handover_skus_sku ON public.asset_handover_skus USING btree (sku_id);


-- public.audit_session_items definition

-- Drop table

-- DROP TABLE public.audit_session_items;

CREATE TABLE public.audit_session_items (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	session_id uuid NOT NULL,
	equipment_id uuid NOT NULL,
	sku_id uuid NULL,
	sku_code varchar(50) NULL,
	is_found bool NULL,
	is_auto_confirmed bool DEFAULT false NOT NULL,
	system_quantity int4 NULL,
	counted_quantity int4 NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	batch_id uuid NULL,
	CONSTRAINT audit_session_items_pkey PRIMARY KEY (id),
	CONSTRAINT fk_asi_batch FOREIGN KEY (batch_id) REFERENCES public.import_batches(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_asi_equipment FOREIGN KEY (equipment_id) REFERENCES public.equipment(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_asi_session FOREIGN KEY (session_id) REFERENCES public.audit_sessions(id) ON DELETE CASCADE ON UPDATE CASCADE,
	CONSTRAINT fk_asi_sku FOREIGN KEY (sku_id) REFERENCES public.equipment_skus(id) ON DELETE RESTRICT ON UPDATE CASCADE
);
CREATE INDEX idx_asi_batch ON public.audit_session_items USING btree (batch_id) WHERE (batch_id IS NOT NULL);
CREATE INDEX idx_asi_equipment ON public.audit_session_items USING btree (equipment_id);
CREATE INDEX idx_asi_session ON public.audit_session_items USING btree (session_id);
CREATE UNIQUE INDEX idx_asi_session_sku ON public.audit_session_items USING btree (session_id, sku_id) WHERE (sku_id IS NOT NULL);
CREATE INDEX idx_asi_sku_code ON public.audit_session_items USING btree (session_id, sku_code) WHERE (sku_code IS NOT NULL);
CREATE UNIQUE INDEX uq_asi_session_batch ON public.audit_session_items USING btree (session_id, batch_id) WHERE (batch_id IS NOT NULL);

-- Table Triggers

create trigger set_updated_at_audit_session_items before
update
    on
    public.audit_session_items for each row execute function trigger_set_updated_at();


-- public.audit_session_scans definition

-- Drop table

-- DROP TABLE public.audit_session_scans;

CREATE TABLE public.audit_session_scans (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	audit_session_id uuid NOT NULL,
	audit_session_item_id uuid NULL,
	equipment_id uuid NULL,
	label_no varchar(10) NULL,
	label_code varchar(100) NOT NULL,
	scan_result varchar(30) NOT NULL,
	scanned_by uuid NULL,
	scanned_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT audit_session_scans_pkey PRIMARY KEY (id),
	CONSTRAINT audit_session_scans_scan_result_check CHECK (((scan_result)::text = ANY ((ARRAY['VALID'::character varying, 'DUPLICATE'::character varying, 'MISSING'::character varying, 'UNKNOWN'::character varying, 'WRONG_BATCH'::character varying, 'OUT_OF_RANGE'::character varying, 'INVALID_FORMAT'::character varying, 'INVALID_TYPE'::character varying])::text[]))),
	CONSTRAINT fk_ass_equipment FOREIGN KEY (equipment_id) REFERENCES public.equipment(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_ass_item FOREIGN KEY (audit_session_item_id) REFERENCES public.audit_session_items(id) ON DELETE CASCADE ON UPDATE CASCADE,
	CONSTRAINT fk_ass_scanned_by FOREIGN KEY (scanned_by) REFERENCES public.users(id) ON DELETE SET NULL ON UPDATE CASCADE,
	CONSTRAINT fk_ass_session FOREIGN KEY (audit_session_id) REFERENCES public.audit_sessions(id) ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE INDEX idx_ass_item ON public.audit_session_scans USING btree (audit_session_item_id);
CREATE INDEX idx_ass_session_result ON public.audit_session_scans USING btree (audit_session_id, scan_result);
CREATE UNIQUE INDEX uq_ass_valid_label_per_session ON public.audit_session_scans USING btree (audit_session_id, label_code) WHERE ((scan_result)::text = 'VALID'::text);


-- public.borrow_extension_blockers definition

-- Drop table

-- DROP TABLE public.borrow_extension_blockers;

CREATE TABLE public.borrow_extension_blockers (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	created_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	updated_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	deleted_at timestamptz NULL,
	extension_id uuid NOT NULL,
	blocking_borrow_request_id uuid NOT NULL,
	CONSTRAINT borrow_extension_blockers_pkey PRIMARY KEY (id),
	CONSTRAINT uq_borrow_extension_blocker UNIQUE (extension_id, blocking_borrow_request_id),
	CONSTRAINT borrow_extension_blockers_blocking_borrow_request_id_fkey FOREIGN KEY (blocking_borrow_request_id) REFERENCES public.borrow_requests(id),
	CONSTRAINT borrow_extension_blockers_extension_id_fkey FOREIGN KEY (extension_id) REFERENCES public.borrow_extension_requests(id)
);
CREATE INDEX idx_borrow_extension_blocker_blocking_id ON public.borrow_extension_blockers USING btree (blocking_borrow_request_id);
CREATE INDEX idx_borrow_extension_blocker_extension_id ON public.borrow_extension_blockers USING btree (extension_id);


-- public.borrow_extension_email_sent definition

-- Drop table

-- DROP TABLE public.borrow_extension_email_sent;

CREATE TABLE public.borrow_extension_email_sent (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	extension_id uuid NOT NULL,
	email_type varchar(50) NOT NULL,
	recipient_email varchar(150) NOT NULL,
	sent_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT borrow_extension_email_sent_pkey PRIMARY KEY (id),
	CONSTRAINT borrow_extension_email_sent_extension_id_fkey FOREIGN KEY (extension_id) REFERENCES public.borrow_extension_requests(id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX uq_borrow_extension_email_sent ON public.borrow_extension_email_sent USING btree (extension_id, email_type, recipient_email);


-- public.borrow_extension_inapp_sent definition

-- Drop table

-- DROP TABLE public.borrow_extension_inapp_sent;

CREATE TABLE public.borrow_extension_inapp_sent (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	extension_id uuid NOT NULL,
	notification_type varchar(50) NOT NULL,
	user_id uuid NOT NULL,
	sent_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT borrow_extension_inapp_sent_pkey PRIMARY KEY (id),
	CONSTRAINT borrow_extension_inapp_sent_extension_id_fkey FOREIGN KEY (extension_id) REFERENCES public.borrow_extension_requests(id) ON DELETE CASCADE,
	CONSTRAINT borrow_extension_inapp_sent_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX uq_borrow_extension_inapp_sent ON public.borrow_extension_inapp_sent USING btree (extension_id, notification_type, user_id);


-- public.borrow_items definition

-- Drop table

-- DROP TABLE public.borrow_items;

CREATE TABLE public.borrow_items (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	sku_id uuid NOT NULL,
	return_condition varchar(10) NULL,
	damage_description text NULL,
	damage_image_urls jsonb NULL,
	borrow_request_detail_id uuid NOT NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	deleted_at timestamptz NULL,
	return_submitted_at timestamptz NULL,
	return_confirmed_by_admin bool DEFAULT false NOT NULL,
	lecturer_return_condition varchar(15) NULL,
	CONSTRAINT borrow_items_lecturer_return_condition_check CHECK (((lecturer_return_condition IS NULL) OR ((lecturer_return_condition)::text = ANY ((ARRAY['GOOD'::character varying, 'DAMAGED'::character varying, 'LOST'::character varying])::text[])))),
	CONSTRAINT borrow_items_pkey PRIMARY KEY (id),
	CONSTRAINT borrow_items_return_condition_check CHECK (((return_condition IS NULL) OR ((return_condition)::text = ANY ((ARRAY['GOOD'::character varying, 'DAMAGED'::character varying, 'LOST'::character varying])::text[])))),
	CONSTRAINT fk_borrow_item_detail FOREIGN KEY (borrow_request_detail_id) REFERENCES public.borrow_request_lines(id) ON DELETE CASCADE ON UPDATE CASCADE,
	CONSTRAINT fk_item_sku FOREIGN KEY (sku_id) REFERENCES public.equipment_skus(id) ON DELETE RESTRICT ON UPDATE CASCADE
);

-- Table Triggers

create trigger set_updated_at_borrow_items before
update
    on
    public.borrow_items for each row execute function trigger_set_updated_at();


-- public.borrow_schedule_conflict_participants definition

-- Drop table

-- DROP TABLE public.borrow_schedule_conflict_participants;

CREATE TABLE public.borrow_schedule_conflict_participants (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	created_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	updated_at timestamptz DEFAULT CURRENT_TIMESTAMP NULL,
	deleted_at timestamptz NULL,
	conflict_id uuid NOT NULL,
	participant_type varchar(20) NOT NULL,
	borrow_request_id uuid NULL,
	detail_id uuid NULL,
	requested_quantity int4 DEFAULT 0 NOT NULL,
	CONSTRAINT borrow_schedule_conflict_participants_pkey PRIMARY KEY (id),
	CONSTRAINT chk_borrow_conflict_participant_type CHECK (((participant_type)::text = ANY ((ARRAY['EXTENSION'::character varying, 'PENDING_DETAIL'::character varying])::text[]))),
	CONSTRAINT borrow_schedule_conflict_participants_borrow_request_id_fkey FOREIGN KEY (borrow_request_id) REFERENCES public.borrow_requests(id),
	CONSTRAINT borrow_schedule_conflict_participants_conflict_id_fkey FOREIGN KEY (conflict_id) REFERENCES public.borrow_schedule_conflicts(id),
	CONSTRAINT borrow_schedule_conflict_participants_detail_id_fkey FOREIGN KEY (detail_id) REFERENCES public.borrow_request_lines(id)
);
CREATE INDEX idx_borrow_conflict_participant_conflict_id ON public.borrow_schedule_conflict_participants USING btree (conflict_id);


-- public.equipment_sku_logs definition

-- Drop table

-- DROP TABLE public.equipment_sku_logs;

CREATE TABLE public.equipment_sku_logs (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	sku_id uuid NOT NULL,
	from_status varchar(15) NULL,
	to_status varchar(15) NOT NULL,
	changed_by uuid NULL,
	"source" varchar(30) NOT NULL,
	notes text NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT equipment_sku_logs_pkey PRIMARY KEY (id),
	CONSTRAINT equipment_sku_logs_changed_by_fkey FOREIGN KEY (changed_by) REFERENCES public.users(id) ON DELETE SET NULL,
	CONSTRAINT equipment_sku_logs_sku_id_fkey FOREIGN KEY (sku_id) REFERENCES public.equipment_skus(id) ON DELETE CASCADE
);
CREATE INDEX idx_sku_logs_created_at ON public.equipment_sku_logs USING btree (created_at DESC);
CREATE INDEX idx_sku_logs_sku_id ON public.equipment_sku_logs USING btree (sku_id);


-- public.liquidation_records definition

-- Drop table

-- DROP TABLE public.liquidation_records;

CREATE TABLE public.liquidation_records (
	id uuid DEFAULT gen_random_uuid() NOT NULL,
	sale_ticket_id uuid NOT NULL,
	sale_ticket_item_id uuid NOT NULL,
	management_type varchar(15) NOT NULL,
	equipment_id uuid NOT NULL,
	sku_id uuid NULL,
	sku_code varchar(50) NULL,
	quantity int4 DEFAULT 1 NOT NULL,
	sale_price numeric(14, 2) NULL,
	buyer varchar(200) NULL,
	sold_at timestamptz NOT NULL,
	notes text NULL,
	created_by uuid NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	updated_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT liquidation_records_management_type_check CHECK (((management_type)::text = ANY ((ARRAY['BY_SERIAL'::character varying, 'BY_QUANTITY'::character varying])::text[]))),
	CONSTRAINT liquidation_records_pkey PRIMARY KEY (id),
	CONSTRAINT liquidation_records_quantity_check CHECK ((quantity >= 1)),
	CONSTRAINT fk_lr_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON DELETE SET NULL ON UPDATE CASCADE,
	CONSTRAINT fk_lr_equipment FOREIGN KEY (equipment_id) REFERENCES public.equipment(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_lr_sale_ticket FOREIGN KEY (sale_ticket_id) REFERENCES public.sale_tickets(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_lr_sale_ticket_item FOREIGN KEY (sale_ticket_item_id) REFERENCES public.sale_ticket_items(id) ON DELETE RESTRICT ON UPDATE CASCADE,
	CONSTRAINT fk_lr_sku FOREIGN KEY (sku_id) REFERENCES public.equipment_skus(id) ON DELETE SET NULL ON UPDATE CASCADE
);
CREATE INDEX idx_liquidation_records_sold_at ON public.liquidation_records USING btree (sold_at DESC);
CREATE INDEX idx_lr_equipment ON public.liquidation_records USING btree (equipment_id);
CREATE INDEX idx_lr_sale_ticket ON public.liquidation_records USING btree (sale_ticket_id);
CREATE INDEX idx_lr_sku ON public.liquidation_records USING btree (sku_id);
CREATE INDEX idx_lr_sold_at ON public.liquidation_records USING btree (sold_at DESC);

-- Table Triggers

create trigger set_updated_at_liquidation_records before
update
    on
    public.liquidation_records for each row execute function trigger_set_updated_at();


-- public.maintenance_records definition

-- Drop table

-- DROP TABLE public.maintenance_records;

CREATE TABLE public.maintenance_records (
	id uuid DEFAULT uuid_generate_v4() NOT NULL,
	sku_id uuid NOT NULL,
	reported_by uuid NULL,
	borrow_item_id uuid NULL,
	description text NULL,
	image_urls jsonb NULL,
	status varchar(15) DEFAULT 'open'::character varying NOT NULL,
	resolved_at timestamptz NULL,
	created_at timestamptz DEFAULT now() NOT NULL,
	CONSTRAINT maintenance_records_pkey PRIMARY KEY (id),
	CONSTRAINT maintenance_records_status_check CHECK (((status)::text = ANY ((ARRAY['open'::character varying, 'in_repair'::character varying, 'resolved'::character varying, 'written_off'::character varying])::text[]))),
	CONSTRAINT fk_maint_borrow_item FOREIGN KEY (borrow_item_id) REFERENCES public.borrow_items(id) ON DELETE SET NULL ON UPDATE CASCADE,
	CONSTRAINT fk_maint_reporter FOREIGN KEY (reported_by) REFERENCES public.users(id) ON DELETE SET NULL ON UPDATE CASCADE,
	CONSTRAINT fk_maint_sku FOREIGN KEY (sku_id) REFERENCES public.equipment_skus(id) ON DELETE RESTRICT ON UPDATE CASCADE
);



-- DROP FUNCTION public.cash_dist(money, money);

CREATE OR REPLACE FUNCTION public.cash_dist(money, money)
 RETURNS money
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$cash_dist$function$
;

-- DROP FUNCTION public.date_dist(date, date);

CREATE OR REPLACE FUNCTION public.date_dist(date, date)
 RETURNS integer
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$date_dist$function$
;

-- DROP FUNCTION public.float4_dist(float4, float4);

CREATE OR REPLACE FUNCTION public.float4_dist(real, real)
 RETURNS real
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$float4_dist$function$
;

-- DROP FUNCTION public.float8_dist(float8, float8);

CREATE OR REPLACE FUNCTION public.float8_dist(double precision, double precision)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$float8_dist$function$
;

-- DROP FUNCTION public.gbt_bit_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_bit_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bit_compress$function$
;

-- DROP FUNCTION public.gbt_bit_consistent(internal, bit, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_bit_consistent(internal, bit, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bit_consistent$function$
;

-- DROP FUNCTION public.gbt_bit_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_bit_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bit_penalty$function$
;

-- DROP FUNCTION public.gbt_bit_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_bit_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bit_picksplit$function$
;

-- DROP FUNCTION public.gbt_bit_same(gbtreekey_var, gbtreekey_var, internal);

CREATE OR REPLACE FUNCTION public.gbt_bit_same(gbtreekey_var, gbtreekey_var, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bit_same$function$
;

-- DROP FUNCTION public.gbt_bit_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_bit_union(internal, internal)
 RETURNS gbtreekey_var
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bit_union$function$
;

-- DROP FUNCTION public.gbt_bool_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_bool_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE STRICT
AS '$libdir/btree_gist', $function$gbt_bool_compress$function$
;

-- DROP FUNCTION public.gbt_bool_consistent(internal, bool, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_bool_consistent(internal, boolean, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE STRICT
AS '$libdir/btree_gist', $function$gbt_bool_consistent$function$
;

-- DROP FUNCTION public.gbt_bool_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_bool_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE STRICT
AS '$libdir/btree_gist', $function$gbt_bool_fetch$function$
;

-- DROP FUNCTION public.gbt_bool_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_bool_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE STRICT
AS '$libdir/btree_gist', $function$gbt_bool_penalty$function$
;

-- DROP FUNCTION public.gbt_bool_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_bool_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE STRICT
AS '$libdir/btree_gist', $function$gbt_bool_picksplit$function$
;

-- DROP FUNCTION public.gbt_bool_same(gbtreekey2, gbtreekey2, internal);

CREATE OR REPLACE FUNCTION public.gbt_bool_same(gbtreekey2, gbtreekey2, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE STRICT
AS '$libdir/btree_gist', $function$gbt_bool_same$function$
;

-- DROP FUNCTION public.gbt_bool_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_bool_union(internal, internal)
 RETURNS gbtreekey2
 LANGUAGE c
 IMMUTABLE STRICT
AS '$libdir/btree_gist', $function$gbt_bool_union$function$
;

-- DROP FUNCTION public.gbt_bpchar_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_bpchar_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bpchar_compress$function$
;

-- DROP FUNCTION public.gbt_bpchar_consistent(internal, bpchar, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_bpchar_consistent(internal, character, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bpchar_consistent$function$
;

-- DROP FUNCTION public.gbt_bytea_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_bytea_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bytea_compress$function$
;

-- DROP FUNCTION public.gbt_bytea_consistent(internal, bytea, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_bytea_consistent(internal, bytea, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bytea_consistent$function$
;

-- DROP FUNCTION public.gbt_bytea_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_bytea_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bytea_penalty$function$
;

-- DROP FUNCTION public.gbt_bytea_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_bytea_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bytea_picksplit$function$
;

-- DROP FUNCTION public.gbt_bytea_same(gbtreekey_var, gbtreekey_var, internal);

CREATE OR REPLACE FUNCTION public.gbt_bytea_same(gbtreekey_var, gbtreekey_var, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bytea_same$function$
;

-- DROP FUNCTION public.gbt_bytea_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_bytea_union(internal, internal)
 RETURNS gbtreekey_var
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_bytea_union$function$
;

-- DROP FUNCTION public.gbt_cash_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_cash_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_cash_compress$function$
;

-- DROP FUNCTION public.gbt_cash_consistent(internal, money, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_cash_consistent(internal, money, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_cash_consistent$function$
;

-- DROP FUNCTION public.gbt_cash_distance(internal, money, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_cash_distance(internal, money, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_cash_distance$function$
;

-- DROP FUNCTION public.gbt_cash_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_cash_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_cash_fetch$function$
;

-- DROP FUNCTION public.gbt_cash_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_cash_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_cash_penalty$function$
;

-- DROP FUNCTION public.gbt_cash_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_cash_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_cash_picksplit$function$
;

-- DROP FUNCTION public.gbt_cash_same(gbtreekey16, gbtreekey16, internal);

CREATE OR REPLACE FUNCTION public.gbt_cash_same(gbtreekey16, gbtreekey16, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_cash_same$function$
;

-- DROP FUNCTION public.gbt_cash_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_cash_union(internal, internal)
 RETURNS gbtreekey16
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_cash_union$function$
;

-- DROP FUNCTION public.gbt_date_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_date_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_date_compress$function$
;

-- DROP FUNCTION public.gbt_date_consistent(internal, date, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_date_consistent(internal, date, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_date_consistent$function$
;

-- DROP FUNCTION public.gbt_date_distance(internal, date, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_date_distance(internal, date, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_date_distance$function$
;

-- DROP FUNCTION public.gbt_date_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_date_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_date_fetch$function$
;

-- DROP FUNCTION public.gbt_date_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_date_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_date_penalty$function$
;

-- DROP FUNCTION public.gbt_date_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_date_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_date_picksplit$function$
;

-- DROP FUNCTION public.gbt_date_same(gbtreekey8, gbtreekey8, internal);

CREATE OR REPLACE FUNCTION public.gbt_date_same(gbtreekey8, gbtreekey8, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_date_same$function$
;

-- DROP FUNCTION public.gbt_date_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_date_union(internal, internal)
 RETURNS gbtreekey8
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_date_union$function$
;

-- DROP FUNCTION public.gbt_decompress(internal);

CREATE OR REPLACE FUNCTION public.gbt_decompress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_decompress$function$
;

-- DROP FUNCTION public.gbt_enum_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_enum_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_enum_compress$function$
;

-- DROP FUNCTION public.gbt_enum_consistent(internal, anyenum, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_enum_consistent(internal, anyenum, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_enum_consistent$function$
;

-- DROP FUNCTION public.gbt_enum_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_enum_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_enum_fetch$function$
;

-- DROP FUNCTION public.gbt_enum_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_enum_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_enum_penalty$function$
;

-- DROP FUNCTION public.gbt_enum_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_enum_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_enum_picksplit$function$
;

-- DROP FUNCTION public.gbt_enum_same(gbtreekey8, gbtreekey8, internal);

CREATE OR REPLACE FUNCTION public.gbt_enum_same(gbtreekey8, gbtreekey8, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_enum_same$function$
;

-- DROP FUNCTION public.gbt_enum_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_enum_union(internal, internal)
 RETURNS gbtreekey8
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_enum_union$function$
;

-- DROP FUNCTION public.gbt_float4_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_float4_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float4_compress$function$
;

-- DROP FUNCTION public.gbt_float4_consistent(internal, float4, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_float4_consistent(internal, real, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float4_consistent$function$
;

-- DROP FUNCTION public.gbt_float4_distance(internal, float4, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_float4_distance(internal, real, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float4_distance$function$
;

-- DROP FUNCTION public.gbt_float4_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_float4_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float4_fetch$function$
;

-- DROP FUNCTION public.gbt_float4_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_float4_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float4_penalty$function$
;

-- DROP FUNCTION public.gbt_float4_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_float4_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float4_picksplit$function$
;

-- DROP FUNCTION public.gbt_float4_same(gbtreekey8, gbtreekey8, internal);

CREATE OR REPLACE FUNCTION public.gbt_float4_same(gbtreekey8, gbtreekey8, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float4_same$function$
;

-- DROP FUNCTION public.gbt_float4_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_float4_union(internal, internal)
 RETURNS gbtreekey8
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float4_union$function$
;

-- DROP FUNCTION public.gbt_float8_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_float8_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float8_compress$function$
;

-- DROP FUNCTION public.gbt_float8_consistent(internal, float8, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_float8_consistent(internal, double precision, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float8_consistent$function$
;

-- DROP FUNCTION public.gbt_float8_distance(internal, float8, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_float8_distance(internal, double precision, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float8_distance$function$
;

-- DROP FUNCTION public.gbt_float8_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_float8_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float8_fetch$function$
;

-- DROP FUNCTION public.gbt_float8_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_float8_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float8_penalty$function$
;

-- DROP FUNCTION public.gbt_float8_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_float8_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float8_picksplit$function$
;

-- DROP FUNCTION public.gbt_float8_same(gbtreekey16, gbtreekey16, internal);

CREATE OR REPLACE FUNCTION public.gbt_float8_same(gbtreekey16, gbtreekey16, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float8_same$function$
;

-- DROP FUNCTION public.gbt_float8_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_float8_union(internal, internal)
 RETURNS gbtreekey16
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_float8_union$function$
;

-- DROP FUNCTION public.gbt_inet_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_inet_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_inet_compress$function$
;

-- DROP FUNCTION public.gbt_inet_consistent(internal, inet, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_inet_consistent(internal, inet, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_inet_consistent$function$
;

-- DROP FUNCTION public.gbt_inet_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_inet_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_inet_penalty$function$
;

-- DROP FUNCTION public.gbt_inet_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_inet_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_inet_picksplit$function$
;

-- DROP FUNCTION public.gbt_inet_same(gbtreekey16, gbtreekey16, internal);

CREATE OR REPLACE FUNCTION public.gbt_inet_same(gbtreekey16, gbtreekey16, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_inet_same$function$
;

-- DROP FUNCTION public.gbt_inet_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_inet_union(internal, internal)
 RETURNS gbtreekey16
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_inet_union$function$
;

-- DROP FUNCTION public.gbt_int2_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_int2_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int2_compress$function$
;

-- DROP FUNCTION public.gbt_int2_consistent(internal, int2, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_int2_consistent(internal, smallint, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int2_consistent$function$
;

-- DROP FUNCTION public.gbt_int2_distance(internal, int2, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_int2_distance(internal, smallint, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int2_distance$function$
;

-- DROP FUNCTION public.gbt_int2_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_int2_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int2_fetch$function$
;

-- DROP FUNCTION public.gbt_int2_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_int2_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int2_penalty$function$
;

-- DROP FUNCTION public.gbt_int2_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_int2_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int2_picksplit$function$
;

-- DROP FUNCTION public.gbt_int2_same(gbtreekey4, gbtreekey4, internal);

CREATE OR REPLACE FUNCTION public.gbt_int2_same(gbtreekey4, gbtreekey4, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int2_same$function$
;

-- DROP FUNCTION public.gbt_int2_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_int2_union(internal, internal)
 RETURNS gbtreekey4
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int2_union$function$
;

-- DROP FUNCTION public.gbt_int4_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_int4_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int4_compress$function$
;

-- DROP FUNCTION public.gbt_int4_consistent(internal, int4, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_int4_consistent(internal, integer, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int4_consistent$function$
;

-- DROP FUNCTION public.gbt_int4_distance(internal, int4, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_int4_distance(internal, integer, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int4_distance$function$
;

-- DROP FUNCTION public.gbt_int4_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_int4_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int4_fetch$function$
;

-- DROP FUNCTION public.gbt_int4_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_int4_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int4_penalty$function$
;

-- DROP FUNCTION public.gbt_int4_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_int4_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int4_picksplit$function$
;

-- DROP FUNCTION public.gbt_int4_same(gbtreekey8, gbtreekey8, internal);

CREATE OR REPLACE FUNCTION public.gbt_int4_same(gbtreekey8, gbtreekey8, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int4_same$function$
;

-- DROP FUNCTION public.gbt_int4_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_int4_union(internal, internal)
 RETURNS gbtreekey8
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int4_union$function$
;

-- DROP FUNCTION public.gbt_int8_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_int8_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int8_compress$function$
;

-- DROP FUNCTION public.gbt_int8_consistent(internal, int8, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_int8_consistent(internal, bigint, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int8_consistent$function$
;

-- DROP FUNCTION public.gbt_int8_distance(internal, int8, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_int8_distance(internal, bigint, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int8_distance$function$
;

-- DROP FUNCTION public.gbt_int8_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_int8_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int8_fetch$function$
;

-- DROP FUNCTION public.gbt_int8_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_int8_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int8_penalty$function$
;

-- DROP FUNCTION public.gbt_int8_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_int8_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int8_picksplit$function$
;

-- DROP FUNCTION public.gbt_int8_same(gbtreekey16, gbtreekey16, internal);

CREATE OR REPLACE FUNCTION public.gbt_int8_same(gbtreekey16, gbtreekey16, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int8_same$function$
;

-- DROP FUNCTION public.gbt_int8_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_int8_union(internal, internal)
 RETURNS gbtreekey16
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_int8_union$function$
;

-- DROP FUNCTION public.gbt_intv_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_intv_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_intv_compress$function$
;

-- DROP FUNCTION public.gbt_intv_consistent(internal, interval, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_intv_consistent(internal, interval, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_intv_consistent$function$
;

-- DROP FUNCTION public.gbt_intv_decompress(internal);

CREATE OR REPLACE FUNCTION public.gbt_intv_decompress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_intv_decompress$function$
;

-- DROP FUNCTION public.gbt_intv_distance(internal, interval, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_intv_distance(internal, interval, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_intv_distance$function$
;

-- DROP FUNCTION public.gbt_intv_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_intv_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_intv_fetch$function$
;

-- DROP FUNCTION public.gbt_intv_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_intv_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_intv_penalty$function$
;

-- DROP FUNCTION public.gbt_intv_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_intv_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_intv_picksplit$function$
;

-- DROP FUNCTION public.gbt_intv_same(gbtreekey32, gbtreekey32, internal);

CREATE OR REPLACE FUNCTION public.gbt_intv_same(gbtreekey32, gbtreekey32, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_intv_same$function$
;

-- DROP FUNCTION public.gbt_intv_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_intv_union(internal, internal)
 RETURNS gbtreekey32
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_intv_union$function$
;

-- DROP FUNCTION public.gbt_macad8_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_macad8_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad8_compress$function$
;

-- DROP FUNCTION public.gbt_macad8_consistent(internal, macaddr8, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_macad8_consistent(internal, macaddr8, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad8_consistent$function$
;

-- DROP FUNCTION public.gbt_macad8_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_macad8_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad8_fetch$function$
;

-- DROP FUNCTION public.gbt_macad8_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_macad8_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad8_penalty$function$
;

-- DROP FUNCTION public.gbt_macad8_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_macad8_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad8_picksplit$function$
;

-- DROP FUNCTION public.gbt_macad8_same(gbtreekey16, gbtreekey16, internal);

CREATE OR REPLACE FUNCTION public.gbt_macad8_same(gbtreekey16, gbtreekey16, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad8_same$function$
;

-- DROP FUNCTION public.gbt_macad8_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_macad8_union(internal, internal)
 RETURNS gbtreekey16
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad8_union$function$
;

-- DROP FUNCTION public.gbt_macad_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_macad_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad_compress$function$
;

-- DROP FUNCTION public.gbt_macad_consistent(internal, macaddr, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_macad_consistent(internal, macaddr, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad_consistent$function$
;

-- DROP FUNCTION public.gbt_macad_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_macad_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad_fetch$function$
;

-- DROP FUNCTION public.gbt_macad_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_macad_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad_penalty$function$
;

-- DROP FUNCTION public.gbt_macad_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_macad_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad_picksplit$function$
;

-- DROP FUNCTION public.gbt_macad_same(gbtreekey16, gbtreekey16, internal);

CREATE OR REPLACE FUNCTION public.gbt_macad_same(gbtreekey16, gbtreekey16, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad_same$function$
;

-- DROP FUNCTION public.gbt_macad_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_macad_union(internal, internal)
 RETURNS gbtreekey16
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_macad_union$function$
;

-- DROP FUNCTION public.gbt_numeric_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_numeric_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_numeric_compress$function$
;

-- DROP FUNCTION public.gbt_numeric_consistent(internal, numeric, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_numeric_consistent(internal, numeric, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_numeric_consistent$function$
;

-- DROP FUNCTION public.gbt_numeric_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_numeric_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_numeric_penalty$function$
;

-- DROP FUNCTION public.gbt_numeric_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_numeric_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_numeric_picksplit$function$
;

-- DROP FUNCTION public.gbt_numeric_same(gbtreekey_var, gbtreekey_var, internal);

CREATE OR REPLACE FUNCTION public.gbt_numeric_same(gbtreekey_var, gbtreekey_var, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_numeric_same$function$
;

-- DROP FUNCTION public.gbt_numeric_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_numeric_union(internal, internal)
 RETURNS gbtreekey_var
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_numeric_union$function$
;

-- DROP FUNCTION public.gbt_oid_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_oid_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_oid_compress$function$
;

-- DROP FUNCTION public.gbt_oid_consistent(internal, oid, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_oid_consistent(internal, oid, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_oid_consistent$function$
;

-- DROP FUNCTION public.gbt_oid_distance(internal, oid, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_oid_distance(internal, oid, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_oid_distance$function$
;

-- DROP FUNCTION public.gbt_oid_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_oid_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_oid_fetch$function$
;

-- DROP FUNCTION public.gbt_oid_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_oid_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_oid_penalty$function$
;

-- DROP FUNCTION public.gbt_oid_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_oid_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_oid_picksplit$function$
;

-- DROP FUNCTION public.gbt_oid_same(gbtreekey8, gbtreekey8, internal);

CREATE OR REPLACE FUNCTION public.gbt_oid_same(gbtreekey8, gbtreekey8, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_oid_same$function$
;

-- DROP FUNCTION public.gbt_oid_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_oid_union(internal, internal)
 RETURNS gbtreekey8
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_oid_union$function$
;

-- DROP FUNCTION public.gbt_text_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_text_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_text_compress$function$
;

-- DROP FUNCTION public.gbt_text_consistent(internal, text, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_text_consistent(internal, text, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_text_consistent$function$
;

-- DROP FUNCTION public.gbt_text_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_text_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_text_penalty$function$
;

-- DROP FUNCTION public.gbt_text_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_text_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_text_picksplit$function$
;

-- DROP FUNCTION public.gbt_text_same(gbtreekey_var, gbtreekey_var, internal);

CREATE OR REPLACE FUNCTION public.gbt_text_same(gbtreekey_var, gbtreekey_var, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_text_same$function$
;

-- DROP FUNCTION public.gbt_text_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_text_union(internal, internal)
 RETURNS gbtreekey_var
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_text_union$function$
;

-- DROP FUNCTION public.gbt_time_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_time_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_time_compress$function$
;

-- DROP FUNCTION public.gbt_time_consistent(internal, time, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_time_consistent(internal, time without time zone, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_time_consistent$function$
;

-- DROP FUNCTION public.gbt_time_distance(internal, time, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_time_distance(internal, time without time zone, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_time_distance$function$
;

-- DROP FUNCTION public.gbt_time_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_time_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_time_fetch$function$
;

-- DROP FUNCTION public.gbt_time_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_time_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_time_penalty$function$
;

-- DROP FUNCTION public.gbt_time_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_time_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_time_picksplit$function$
;

-- DROP FUNCTION public.gbt_time_same(gbtreekey16, gbtreekey16, internal);

CREATE OR REPLACE FUNCTION public.gbt_time_same(gbtreekey16, gbtreekey16, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_time_same$function$
;

-- DROP FUNCTION public.gbt_time_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_time_union(internal, internal)
 RETURNS gbtreekey16
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_time_union$function$
;

-- DROP FUNCTION public.gbt_timetz_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_timetz_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_timetz_compress$function$
;

-- DROP FUNCTION public.gbt_timetz_consistent(internal, timetz, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_timetz_consistent(internal, time with time zone, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_timetz_consistent$function$
;

-- DROP FUNCTION public.gbt_ts_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_ts_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_ts_compress$function$
;

-- DROP FUNCTION public.gbt_ts_consistent(internal, timestamp, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_ts_consistent(internal, timestamp without time zone, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_ts_consistent$function$
;

-- DROP FUNCTION public.gbt_ts_distance(internal, timestamp, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_ts_distance(internal, timestamp without time zone, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_ts_distance$function$
;

-- DROP FUNCTION public.gbt_ts_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_ts_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_ts_fetch$function$
;

-- DROP FUNCTION public.gbt_ts_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_ts_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_ts_penalty$function$
;

-- DROP FUNCTION public.gbt_ts_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_ts_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_ts_picksplit$function$
;

-- DROP FUNCTION public.gbt_ts_same(gbtreekey16, gbtreekey16, internal);

CREATE OR REPLACE FUNCTION public.gbt_ts_same(gbtreekey16, gbtreekey16, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_ts_same$function$
;

-- DROP FUNCTION public.gbt_ts_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_ts_union(internal, internal)
 RETURNS gbtreekey16
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_ts_union$function$
;

-- DROP FUNCTION public.gbt_tstz_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_tstz_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_tstz_compress$function$
;

-- DROP FUNCTION public.gbt_tstz_consistent(internal, timestamptz, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_tstz_consistent(internal, timestamp with time zone, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_tstz_consistent$function$
;

-- DROP FUNCTION public.gbt_tstz_distance(internal, timestamptz, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_tstz_distance(internal, timestamp with time zone, smallint, oid, internal)
 RETURNS double precision
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_tstz_distance$function$
;

-- DROP FUNCTION public.gbt_uuid_compress(internal);

CREATE OR REPLACE FUNCTION public.gbt_uuid_compress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_uuid_compress$function$
;

-- DROP FUNCTION public.gbt_uuid_consistent(internal, uuid, int2, oid, internal);

CREATE OR REPLACE FUNCTION public.gbt_uuid_consistent(internal, uuid, smallint, oid, internal)
 RETURNS boolean
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_uuid_consistent$function$
;

-- DROP FUNCTION public.gbt_uuid_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_uuid_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_uuid_fetch$function$
;

-- DROP FUNCTION public.gbt_uuid_penalty(internal, internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_uuid_penalty(internal, internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_uuid_penalty$function$
;

-- DROP FUNCTION public.gbt_uuid_picksplit(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_uuid_picksplit(internal, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_uuid_picksplit$function$
;

-- DROP FUNCTION public.gbt_uuid_same(gbtreekey32, gbtreekey32, internal);

CREATE OR REPLACE FUNCTION public.gbt_uuid_same(gbtreekey32, gbtreekey32, internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_uuid_same$function$
;

-- DROP FUNCTION public.gbt_uuid_union(internal, internal);

CREATE OR REPLACE FUNCTION public.gbt_uuid_union(internal, internal)
 RETURNS gbtreekey32
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_uuid_union$function$
;

-- DROP FUNCTION public.gbt_var_decompress(internal);

CREATE OR REPLACE FUNCTION public.gbt_var_decompress(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_var_decompress$function$
;

-- DROP FUNCTION public.gbt_var_fetch(internal);

CREATE OR REPLACE FUNCTION public.gbt_var_fetch(internal)
 RETURNS internal
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbt_var_fetch$function$
;

-- DROP FUNCTION public.gbtreekey16_in(cstring);

CREATE OR REPLACE FUNCTION public.gbtreekey16_in(cstring)
 RETURNS gbtreekey16
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_in$function$
;

-- DROP FUNCTION public.gbtreekey16_out(gbtreekey16);

CREATE OR REPLACE FUNCTION public.gbtreekey16_out(gbtreekey16)
 RETURNS cstring
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_out$function$
;

-- DROP FUNCTION public.gbtreekey2_in(cstring);

CREATE OR REPLACE FUNCTION public.gbtreekey2_in(cstring)
 RETURNS gbtreekey2
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_in$function$
;

-- DROP FUNCTION public.gbtreekey2_out(gbtreekey2);

CREATE OR REPLACE FUNCTION public.gbtreekey2_out(gbtreekey2)
 RETURNS cstring
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_out$function$
;

-- DROP FUNCTION public.gbtreekey32_in(cstring);

CREATE OR REPLACE FUNCTION public.gbtreekey32_in(cstring)
 RETURNS gbtreekey32
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_in$function$
;

-- DROP FUNCTION public.gbtreekey32_out(gbtreekey32);

CREATE OR REPLACE FUNCTION public.gbtreekey32_out(gbtreekey32)
 RETURNS cstring
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_out$function$
;

-- DROP FUNCTION public.gbtreekey4_in(cstring);

CREATE OR REPLACE FUNCTION public.gbtreekey4_in(cstring)
 RETURNS gbtreekey4
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_in$function$
;

-- DROP FUNCTION public.gbtreekey4_out(gbtreekey4);

CREATE OR REPLACE FUNCTION public.gbtreekey4_out(gbtreekey4)
 RETURNS cstring
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_out$function$
;

-- DROP FUNCTION public.gbtreekey8_in(cstring);

CREATE OR REPLACE FUNCTION public.gbtreekey8_in(cstring)
 RETURNS gbtreekey8
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_in$function$
;

-- DROP FUNCTION public.gbtreekey8_out(gbtreekey8);

CREATE OR REPLACE FUNCTION public.gbtreekey8_out(gbtreekey8)
 RETURNS cstring
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_out$function$
;

-- DROP FUNCTION public.gbtreekey_var_in(cstring);

CREATE OR REPLACE FUNCTION public.gbtreekey_var_in(cstring)
 RETURNS gbtreekey_var
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_in$function$
;

-- DROP FUNCTION public.gbtreekey_var_out(gbtreekey_var);

CREATE OR REPLACE FUNCTION public.gbtreekey_var_out(gbtreekey_var)
 RETURNS cstring
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$gbtreekey_out$function$
;

-- DROP FUNCTION public.int2_dist(int2, int2);

CREATE OR REPLACE FUNCTION public.int2_dist(smallint, smallint)
 RETURNS smallint
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$int2_dist$function$
;

-- DROP FUNCTION public.int4_dist(int4, int4);

CREATE OR REPLACE FUNCTION public.int4_dist(integer, integer)
 RETURNS integer
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$int4_dist$function$
;

-- DROP FUNCTION public.int8_dist(int8, int8);

CREATE OR REPLACE FUNCTION public.int8_dist(bigint, bigint)
 RETURNS bigint
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$int8_dist$function$
;

-- DROP FUNCTION public.interval_dist(interval, interval);

CREATE OR REPLACE FUNCTION public.interval_dist(interval, interval)
 RETURNS interval
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$interval_dist$function$
;

-- DROP FUNCTION public.oid_dist(oid, oid);

CREATE OR REPLACE FUNCTION public.oid_dist(oid, oid)
 RETURNS oid
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$oid_dist$function$
;

-- DROP FUNCTION public.time_dist(time, time);

CREATE OR REPLACE FUNCTION public.time_dist(time without time zone, time without time zone)
 RETURNS interval
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$time_dist$function$
;

-- DROP FUNCTION public.trigger_set_updated_at();

CREATE OR REPLACE FUNCTION public.trigger_set_updated_at()
 RETURNS trigger
 LANGUAGE plpgsql
AS $function$
BEGIN
  NEW.updated_at = NOW();
  RETURN NEW;
END;
$function$
;

-- DROP FUNCTION public.ts_dist(timestamp, timestamp);

CREATE OR REPLACE FUNCTION public.ts_dist(timestamp without time zone, timestamp without time zone)
 RETURNS interval
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$ts_dist$function$
;

-- DROP FUNCTION public.tstz_dist(timestamptz, timestamptz);

CREATE OR REPLACE FUNCTION public.tstz_dist(timestamp with time zone, timestamp with time zone)
 RETURNS interval
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/btree_gist', $function$tstz_dist$function$
;

-- DROP FUNCTION public.uuid_generate_v1();

CREATE OR REPLACE FUNCTION public.uuid_generate_v1()
 RETURNS uuid
 LANGUAGE c
 PARALLEL SAFE STRICT
AS '$libdir/uuid-ossp', $function$uuid_generate_v1$function$
;

-- DROP FUNCTION public.uuid_generate_v1mc();

CREATE OR REPLACE FUNCTION public.uuid_generate_v1mc()
 RETURNS uuid
 LANGUAGE c
 PARALLEL SAFE STRICT
AS '$libdir/uuid-ossp', $function$uuid_generate_v1mc$function$
;

-- DROP FUNCTION public.uuid_generate_v3(uuid, text);

CREATE OR REPLACE FUNCTION public.uuid_generate_v3(namespace uuid, name text)
 RETURNS uuid
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/uuid-ossp', $function$uuid_generate_v3$function$
;

-- DROP FUNCTION public.uuid_generate_v4();

CREATE OR REPLACE FUNCTION public.uuid_generate_v4()
 RETURNS uuid
 LANGUAGE c
 PARALLEL SAFE STRICT
AS '$libdir/uuid-ossp', $function$uuid_generate_v4$function$
;

-- DROP FUNCTION public.uuid_generate_v5(uuid, text);

CREATE OR REPLACE FUNCTION public.uuid_generate_v5(namespace uuid, name text)
 RETURNS uuid
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/uuid-ossp', $function$uuid_generate_v5$function$
;

-- DROP FUNCTION public.uuid_nil();

CREATE OR REPLACE FUNCTION public.uuid_nil()
 RETURNS uuid
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/uuid-ossp', $function$uuid_nil$function$
;

-- DROP FUNCTION public.uuid_ns_dns();

CREATE OR REPLACE FUNCTION public.uuid_ns_dns()
 RETURNS uuid
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/uuid-ossp', $function$uuid_ns_dns$function$
;

-- DROP FUNCTION public.uuid_ns_oid();

CREATE OR REPLACE FUNCTION public.uuid_ns_oid()
 RETURNS uuid
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/uuid-ossp', $function$uuid_ns_oid$function$
;

-- DROP FUNCTION public.uuid_ns_url();

CREATE OR REPLACE FUNCTION public.uuid_ns_url()
 RETURNS uuid
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/uuid-ossp', $function$uuid_ns_url$function$
;

-- DROP FUNCTION public.uuid_ns_x500();

CREATE OR REPLACE FUNCTION public.uuid_ns_x500()
 RETURNS uuid
 LANGUAGE c
 IMMUTABLE PARALLEL SAFE STRICT
AS '$libdir/uuid-ossp', $function$uuid_ns_x500$function$
;