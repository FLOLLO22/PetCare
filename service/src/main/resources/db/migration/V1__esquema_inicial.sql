-- PetCare: esquema inicial
CREATE TABLE users (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(120) NOT NULL,
    email         VARCHAR(160) NOT NULL,
    phone         VARCHAR(30)  NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('OWNER', 'PLATFORM_ADMIN'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE refresh_tokens (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    token_hash CHAR(64)    NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_refresh_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE vet_profiles (
    user_id        BIGINT       PRIMARY KEY,
    license_number VARCHAR(40)  NOT NULL,
    specialty      VARCHAR(120) NULL,
    status         VARCHAR(20)  NOT NULL,
    reviewed_by    BIGINT       NULL,
    reviewed_at    DATETIME(6)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    CONSTRAINT uk_vet_license UNIQUE (license_number),
    CONSTRAINT fk_vet_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_vet_reviewer FOREIGN KEY (reviewed_by) REFERENCES users (id),
    CONSTRAINT ck_vet_status CHECK (status IN ('PENDING', 'VERIFIED', 'REJECTED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE clinics (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    name       VARCHAR(150) NOT NULL,
    address    VARCHAR(255) NULL,
    phone      VARCHAR(30)  NULL,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    INDEX ix_clinics_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE clinic_memberships (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    clinic_id  BIGINT      NOT NULL,
    user_id    BIGINT      NOT NULL,
    role       VARCHAR(20) NOT NULL,
    active     BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_membership UNIQUE (clinic_id, user_id, role),
    CONSTRAINT fk_membership_clinic FOREIGN KEY (clinic_id) REFERENCES clinics (id),
    CONSTRAINT fk_membership_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_membership_role CHECK (role IN ('CLINIC_ADMIN', 'VET'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE pets (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    owner_id             BIGINT       NOT NULL,
    name                 VARCHAR(80)  NOT NULL,
    species              VARCHAR(20)  NOT NULL,
    breed                VARCHAR(80)  NULL,
    birth_date           DATE         NULL,
    birth_date_estimated BOOLEAN      NOT NULL DEFAULT FALSE,
    sex                  VARCHAR(10)  NOT NULL,
    color                VARCHAR(80)  NULL,
    distinguishing_marks VARCHAR(500) NULL,
    microchip            VARCHAR(40)  NULL,
    photo_key            VARCHAR(80)  NULL,
    active               BOOLEAN      NOT NULL DEFAULT TRUE,
    version              BIGINT       NOT NULL DEFAULT 0,
    created_at           DATETIME(6)  NOT NULL,
    updated_at           DATETIME(6)  NOT NULL,
    CONSTRAINT fk_pets_owner FOREIGN KEY (owner_id) REFERENCES users (id),
    CONSTRAINT ck_pets_species CHECK (species IN ('DOG', 'CAT', 'BIRD', 'RABBIT', 'RODENT', 'REPTILE', 'OTHER')),
    CONSTRAINT ck_pets_sex CHECK (sex IN ('MALE', 'FEMALE', 'UNKNOWN')),
    INDEX ix_pets_owner (owner_id, active)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE weight_records (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id      BIGINT        NOT NULL,
    weight_kg   DECIMAL(6, 2) NOT NULL,
    measured_on DATE          NOT NULL,
    source      VARCHAR(10)   NOT NULL,
    recorded_by BIGINT        NOT NULL,
    clinic_id   BIGINT        NULL,
    created_at  DATETIME(6)   NOT NULL,
    CONSTRAINT fk_weight_pet FOREIGN KEY (pet_id) REFERENCES pets (id),
    CONSTRAINT fk_weight_user FOREIGN KEY (recorded_by) REFERENCES users (id),
    CONSTRAINT fk_weight_clinic FOREIGN KEY (clinic_id) REFERENCES clinics (id),
    CONSTRAINT ck_weight CHECK (weight_kg > 0 AND weight_kg < 1000),
    CONSTRAINT ck_weight_source CHECK (source IN ('OWNER', 'VET')),
    INDEX ix_weight_pet (pet_id, measured_on)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Registros clínicos: cada uno identifica al profesional y la clínica (cuando aplica) y lleva versión.
CREATE TABLE consultations (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id        BIGINT        NOT NULL,
    clinic_id     BIGINT        NOT NULL,
    vet_id        BIGINT        NOT NULL,
    visit_date    DATE          NOT NULL,
    reason        VARCHAR(255)  NOT NULL,
    observations  VARCHAR(2000) NULL,
    diagnosis     VARCHAR(2000) NULL,
    weight_kg     DECIMAL(6, 2) NULL,
    temperature_c DECIMAL(4, 1) NULL,
    version       BIGINT        NOT NULL DEFAULT 0,
    created_at    DATETIME(6)   NOT NULL,
    updated_at    DATETIME(6)   NOT NULL,
    CONSTRAINT fk_cons_pet FOREIGN KEY (pet_id) REFERENCES pets (id),
    CONSTRAINT fk_cons_clinic FOREIGN KEY (clinic_id) REFERENCES clinics (id),
    CONSTRAINT fk_cons_vet FOREIGN KEY (vet_id) REFERENCES users (id),
    INDEX ix_cons_pet (pet_id, visit_date),
    INDEX ix_cons_clinic (clinic_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE vaccinations (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id      BIGINT       NOT NULL,
    vaccine     VARCHAR(120) NOT NULL,
    batch       VARCHAR(60)  NULL,
    applied_on  DATE         NOT NULL,
    next_due_on DATE         NULL,
    source      VARCHAR(10)  NOT NULL,
    clinic_id   BIGINT       NULL,
    vet_id      BIGINT       NULL,
    recorded_by BIGINT       NOT NULL,
    notes       VARCHAR(500) NULL,
    version     BIGINT       NOT NULL DEFAULT 0,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    CONSTRAINT fk_vac_pet FOREIGN KEY (pet_id) REFERENCES pets (id),
    CONSTRAINT fk_vac_clinic FOREIGN KEY (clinic_id) REFERENCES clinics (id),
    CONSTRAINT fk_vac_vet FOREIGN KEY (vet_id) REFERENCES users (id),
    CONSTRAINT fk_vac_user FOREIGN KEY (recorded_by) REFERENCES users (id),
    CONSTRAINT ck_vac_source CHECK (source IN ('OWNER', 'VET')),
    CONSTRAINT ck_vac_dates CHECK (next_due_on IS NULL OR next_due_on >= applied_on),
    INDEX ix_vac_pet (pet_id, applied_on),
    INDEX ix_vac_clinic (clinic_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE dewormings (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id      BIGINT       NOT NULL,
    product     VARCHAR(120) NOT NULL,
    kind        VARCHAR(10)  NOT NULL,
    applied_on  DATE         NOT NULL,
    next_due_on DATE         NULL,
    source      VARCHAR(10)  NOT NULL,
    clinic_id   BIGINT       NULL,
    vet_id      BIGINT       NULL,
    recorded_by BIGINT       NOT NULL,
    notes       VARCHAR(500) NULL,
    version     BIGINT       NOT NULL DEFAULT 0,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    CONSTRAINT fk_dew_pet FOREIGN KEY (pet_id) REFERENCES pets (id),
    CONSTRAINT fk_dew_clinic FOREIGN KEY (clinic_id) REFERENCES clinics (id),
    CONSTRAINT fk_dew_vet FOREIGN KEY (vet_id) REFERENCES users (id),
    CONSTRAINT fk_dew_user FOREIGN KEY (recorded_by) REFERENCES users (id),
    CONSTRAINT ck_dew_source CHECK (source IN ('OWNER', 'VET')),
    CONSTRAINT ck_dew_kind CHECK (kind IN ('INTERNAL', 'EXTERNAL', 'BOTH')),
    CONSTRAINT ck_dew_dates CHECK (next_due_on IS NULL OR next_due_on >= applied_on),
    INDEX ix_dew_pet (pet_id, applied_on)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE treatments (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id          BIGINT        NOT NULL,
    consultation_id BIGINT        NULL,
    clinic_id       BIGINT        NOT NULL,
    vet_id          BIGINT        NOT NULL,
    description     VARCHAR(255)  NOT NULL,
    instructions    VARCHAR(2000) NULL,
    start_on        DATE          NOT NULL,
    end_on          DATE          NULL,
    follow_up_on    DATE          NULL,
    version         BIGINT        NOT NULL DEFAULT 0,
    created_at      DATETIME(6)   NOT NULL,
    updated_at      DATETIME(6)   NOT NULL,
    CONSTRAINT fk_tr_pet FOREIGN KEY (pet_id) REFERENCES pets (id),
    CONSTRAINT fk_tr_cons FOREIGN KEY (consultation_id) REFERENCES consultations (id),
    CONSTRAINT fk_tr_clinic FOREIGN KEY (clinic_id) REFERENCES clinics (id),
    CONSTRAINT fk_tr_vet FOREIGN KEY (vet_id) REFERENCES users (id),
    CONSTRAINT ck_tr_dates CHECK (end_on IS NULL OR end_on >= start_on),
    INDEX ix_tr_pet (pet_id, start_on)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE appointments (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id       BIGINT       NOT NULL,
    clinic_id    BIGINT       NULL,
    place        VARCHAR(150) NULL,
    scheduled_at DATETIME(6)  NOT NULL,
    reason       VARCHAR(255) NOT NULL,
    status       VARCHAR(20)  NOT NULL,
    created_by   BIGINT       NOT NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    CONSTRAINT fk_app_pet FOREIGN KEY (pet_id) REFERENCES pets (id),
    CONSTRAINT fk_app_clinic FOREIGN KEY (clinic_id) REFERENCES clinics (id),
    CONSTRAINT fk_app_user FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_app_status CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED')),
    INDEX ix_app_pet (pet_id, scheduled_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE reminders (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id      BIGINT       NOT NULL,
    type        VARCHAR(20)  NOT NULL,
    title       VARCHAR(150) NOT NULL,
    due_on      DATE         NOT NULL,
    status      VARCHAR(20)  NOT NULL,
    source_type VARCHAR(20)  NULL,
    source_id   BIGINT       NULL,
    notified_at DATETIME(6)  NULL,
    created_by  BIGINT       NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    CONSTRAINT fk_rem_pet FOREIGN KEY (pet_id) REFERENCES pets (id),
    CONSTRAINT fk_rem_user FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_rem_type CHECK (type IN ('VACCINE', 'DEWORMING', 'APPOINTMENT', 'TREATMENT', 'OTHER')),
    CONSTRAINT ck_rem_status CHECK (status IN ('PENDING', 'DONE', 'DISMISSED')),
    INDEX ix_rem_due (status, due_on),
    INDEX ix_rem_pet (pet_id, due_on),
    INDEX ix_rem_source (source_type, source_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE documents (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id       BIGINT       NOT NULL,
    uploaded_by  BIGINT       NOT NULL,
    clinic_id    BIGINT       NULL,
    type         VARCHAR(20)  NOT NULL,
    title        VARCHAR(150) NOT NULL,
    storage_key  VARCHAR(80)  NOT NULL,
    content_type VARCHAR(60)  NOT NULL,
    size_bytes   INT          NOT NULL,
    sha256       CHAR(64)     NOT NULL,
    deleted_at   DATETIME(6)  NULL,
    created_at   DATETIME(6)  NOT NULL,
    CONSTRAINT uk_doc_key UNIQUE (storage_key),
    CONSTRAINT fk_doc_pet FOREIGN KEY (pet_id) REFERENCES pets (id),
    CONSTRAINT fk_doc_user FOREIGN KEY (uploaded_by) REFERENCES users (id),
    CONSTRAINT fk_doc_clinic FOREIGN KEY (clinic_id) REFERENCES clinics (id),
    CONSTRAINT ck_doc_type CHECK (type IN ('PRESCRIPTION', 'CERTIFICATE', 'LAB_RESULT', 'IMAGE', 'OTHER')),
    INDEX ix_doc_pet (pet_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Autorización explícita del propietario para que una clínica consulte (y opcionalmente registre) información.
CREATE TABLE access_grants (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id     BIGINT       NOT NULL,
    clinic_id  BIGINT       NOT NULL,
    granted_by BIGINT       NOT NULL,
    scopes     VARCHAR(100) NOT NULL,
    can_write  BOOLEAN      NOT NULL DEFAULT FALSE,
    expires_at DATETIME(6)  NOT NULL,
    revoked_at DATETIME(6)  NULL,
    created_at DATETIME(6)  NOT NULL,
    CONSTRAINT fk_grant_pet FOREIGN KEY (pet_id) REFERENCES pets (id),
    CONSTRAINT fk_grant_clinic FOREIGN KEY (clinic_id) REFERENCES clinics (id),
    CONSTRAINT fk_grant_user FOREIGN KEY (granted_by) REFERENCES users (id),
    INDEX ix_grant_pet (pet_id, clinic_id, revoked_at, expires_at),
    INDEX ix_grant_clinic (clinic_id, revoked_at, expires_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- QR de identificación: solo datos mínimos que el propietario decide mostrar.
CREATE TABLE pet_tags (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    pet_id            BIGINT       NOT NULL,
    token             VARCHAR(43)  NOT NULL,
    show_photo        BOOLEAN      NOT NULL DEFAULT FALSE,
    show_species      BOOLEAN      NOT NULL DEFAULT TRUE,
    emergency_message VARCHAR(255) NULL,
    contact_phone     VARCHAR(30)  NULL,
    expires_at        DATETIME(6)  NULL,
    revoked_at        DATETIME(6)  NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    CONSTRAINT uk_tag_token UNIQUE (token),
    CONSTRAINT fk_tag_pet FOREIGN KEY (pet_id) REFERENCES pets (id),
    INDEX ix_tag_pet (pet_id, revoked_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE push_subscriptions (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT        NOT NULL,
    endpoint   VARCHAR(1000) NOT NULL,
    endpoint_hash CHAR(64)   NOT NULL,
    p256dh     VARCHAR(200)  NOT NULL,
    auth       VARCHAR(100)  NOT NULL,
    created_at DATETIME(6)   NOT NULL,
    CONSTRAINT uk_push_endpoint UNIQUE (endpoint_hash),
    CONSTRAINT fk_push_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Bitácora: creación y corrección de registros clínicos, accesos de profesionales, permisos compartidos.
CREATE TABLE audit_log (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_id    BIGINT        NULL,
    action      VARCHAR(40)   NOT NULL,
    entity_type VARCHAR(30)   NOT NULL,
    entity_id   BIGINT        NULL,
    pet_id      BIGINT        NULL,
    clinic_id   BIGINT        NULL,
    details     VARCHAR(4000) NULL,
    created_at  DATETIME(6)   NOT NULL,
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_id) REFERENCES users (id),
    INDEX ix_audit_pet (pet_id, created_at),
    INDEX ix_audit_created (created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
