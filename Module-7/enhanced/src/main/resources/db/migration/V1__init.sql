-- =============================================================================
-- V1: contacts and tasks
--
-- Every rule in Contact.java and Task.java is repeated here as a database
-- constraint, so the data stays valid even if a row is written by something
-- other than this application. The Java classes remain the first line of
-- defense (they produce clear 400 messages); these constraints are the backstop.
--
-- Contact's KNOWN DEFECTS are mirrored on purpose: contact_id, first_name and
-- address accept the empty string '', exactly as Contact.java does (see README,
-- "Known Defects"). If the database were stricter than the Java class, an input
-- that passes validation would fail on INSERT with a confusing error instead.
-- Only last_name rejects '' (Contact.setLastName uses trim().isEmpty()).
-- =============================================================================

CREATE TABLE contacts (
    contact_id  VARCHAR(10) NOT NULL,
    first_name  VARCHAR(10) NOT NULL,
    last_name   VARCHAR(10) NOT NULL,
    phone       VARCHAR(10) NOT NULL,
    address     VARCHAR(30) NOT NULL,

    CONSTRAINT pk_contacts PRIMARY KEY (contact_id),
    CONSTRAINT chk_contacts_last_name_not_blank CHECK (btrim(last_name) <> ''),
    CONSTRAINT chk_contacts_phone_10_digits     CHECK (phone ~ '^[0-9]{10}$')
);

CREATE TABLE tasks (
    task_id       VARCHAR(10) NOT NULL,
    contact_id    VARCHAR(10),              -- optional: a task need not belong to a contact
    name          VARCHAR(20) NOT NULL,
    description   VARCHAR(50) NOT NULL,
    base_priority INTEGER     NOT NULL,
    deadline      TIMESTAMP   NOT NULL,
    created_at    TIMESTAMP   NOT NULL,

    CONSTRAINT pk_tasks PRIMARY KEY (task_id),

    -- ON DELETE RESTRICT: a contact that still has tasks cannot be deleted.
    -- ContactService checks this first and answers 409 Conflict with a clear
    -- message; this constraint catches anything that slips past the check
    -- (for example, a task added by a concurrent request).
    CONSTRAINT fk_tasks_contact FOREIGN KEY (contact_id)
        REFERENCES contacts (contact_id) ON DELETE RESTRICT,

    CONSTRAINT chk_tasks_task_id_not_blank      CHECK (btrim(task_id) <> ''),
    CONSTRAINT chk_tasks_contact_id_not_blank   CHECK (contact_id IS NULL OR btrim(contact_id) <> ''),
    CONSTRAINT chk_tasks_name_not_blank         CHECK (btrim(name) <> ''),
    CONSTRAINT chk_tasks_description_not_blank  CHECK (btrim(description) <> ''),
    CONSTRAINT chk_tasks_base_priority_range    CHECK (base_priority BETWEEN 1 AND 5),
    CONSTRAINT chk_tasks_deadline_after_created CHECK (deadline > created_at)
);

-- PostgreSQL does not index foreign keys automatically. Without this index,
-- every contact delete (the RESTRICT check) and every "does this contact have
-- tasks?" lookup would scan the whole tasks table.
CREATE INDEX idx_tasks_contact_id ON tasks (contact_id);
