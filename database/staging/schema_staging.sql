-- SkillBridge Staging MySQL 8.x Database Schema
-- Generated staging-specific copy of database/schema.sql targeting ONLY `skillbridge_staging`.
-- Charset: utf8mb4 for full Unicode support.
-- NOTE: Do NOT execute against local `skillbridge` or `skillbridge_qa`.

CREATE DATABASE IF NOT EXISTS skillbridge_staging
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE skillbridge_staging;

CREATE TABLE IF NOT EXISTS students (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    department VARCHAR(100) NOT NULL,
    academic_year INT NOT NULL DEFAULT 3,
    availability_hours INT NOT NULL DEFAULT 12,
    preferred_role VARCHAR(80) NOT NULL DEFAULT 'Full-Stack Developer',
    bio TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT chk_academic_year CHECK (academic_year BETWEEN 1 AND 6),
    CONSTRAINT chk_availability CHECK (availability_hours BETWEEN 1 AND 60)
);

CREATE TABLE IF NOT EXISTS skills (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(80) NOT NULL UNIQUE,
    category VARCHAR(60) NOT NULL,
    description VARCHAR(255)
);

CREATE TABLE IF NOT EXISTS student_skills (
    student_id BIGINT NOT NULL,
    skill_id BIGINT NOT NULL,
    proficiency_level INT NOT NULL,
    years_experience DECIMAL(3,1) NOT NULL DEFAULT 1.0,
    PRIMARY KEY (student_id, skill_id),
    CONSTRAINT fk_ss_student FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE,
    CONSTRAINT fk_ss_skill FOREIGN KEY (skill_id) REFERENCES skills(id) ON DELETE CASCADE,
    CONSTRAINT chk_ss_proficiency CHECK (proficiency_level BETWEEN 1 AND 5)
);

CREATE TABLE IF NOT EXISTS projects (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    title VARCHAR(150) NOT NULL,
    description TEXT NOT NULL,
    category VARCHAR(80) NOT NULL,
    status ENUM('OPEN', 'IN_PROGRESS', 'COMPLETED', 'CLOSED') NOT NULL DEFAULT 'OPEN',
    max_team_size INT NOT NULL DEFAULT 4,
    deadline_weeks INT NOT NULL DEFAULT 8,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_proj_owner FOREIGN KEY (owner_id) REFERENCES students(id) ON DELETE CASCADE,
    CONSTRAINT chk_max_team_size CHECK (max_team_size BETWEEN 1 AND 12)
);

CREATE TABLE IF NOT EXISTS project_skill_requirements (
    project_id BIGINT NOT NULL,
    skill_id BIGINT NOT NULL,
    min_proficiency INT NOT NULL,
    weight DECIMAL(4,2) NOT NULL DEFAULT 1.00,
    mandatory BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (project_id, skill_id),
    CONSTRAINT fk_psr_project FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_psr_skill FOREIGN KEY (skill_id) REFERENCES skills(id) ON DELETE CASCADE,
    CONSTRAINT chk_psr_proficiency CHECK (min_proficiency BETWEEN 1 AND 5),
    CONSTRAINT chk_psr_weight CHECK (weight > 0 AND weight <= 10.00)
);

CREATE TABLE IF NOT EXISTS project_members (
    project_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    project_role VARCHAR(80) NOT NULL DEFAULT 'Member',
    joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (project_id, student_id),
    CONSTRAINT fk_pm_project FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_pm_student FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS team_invitations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    sender_id BIGINT NOT NULL,
    recipient_id BIGINT NOT NULL,
    proposed_role VARCHAR(80) NOT NULL DEFAULT 'Contributor',
    message TEXT,
    match_score_snapshot DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    status ENUM('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED') NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    responded_at TIMESTAMP NULL,
    CONSTRAINT fk_inv_project FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_inv_sender FOREIGN KEY (sender_id) REFERENCES students(id) ON DELETE CASCADE,
    CONSTRAINT fk_inv_recipient FOREIGN KEY (recipient_id) REFERENCES students(id) ON DELETE CASCADE
);

CREATE INDEX idx_projects_status ON projects(status);
CREATE INDEX idx_invitations_recipient_status ON team_invitations(recipient_id, status);
CREATE INDEX idx_invitations_project_status ON team_invitations(project_id, status);
