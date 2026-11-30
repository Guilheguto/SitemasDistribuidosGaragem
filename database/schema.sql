-- ============================================================================
-- Banco do sistema de estacionamento (MySQL 8 / InnoDB / utf8mb4) - EP3
--
-- OPCIONAL: o servidor executa o equivalente disto sozinho ao clicar em
-- "Iniciar servidor" (DatabaseInitializer), inclusive migrando dados da EP2.
-- Use este arquivo se preferir criar o banco manualmente ou recomeçar do zero.
-- ============================================================================

CREATE DATABASE IF NOT EXISTS sistemasdistribuidosdb CHARACTER SET utf8mb4;
USE sistemasdistribuidosdb;

-- Para recomeçar do zero, descomente (APAGA TODOS OS DADOS):
-- DROP TABLE IF EXISTS tickets, parking_spots, vehicles, active_sessions, users;

CREATE TABLE IF NOT EXISTS users (
    name          VARCHAR(60)  NOT NULL,
    username      VARCHAR(20)  NOT NULL PRIMARY KEY,
    password      VARCHAR(255) NOT NULL,
    creation_date TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    is_admin      BOOLEAN      NOT NULL DEFAULT FALSE            -- role: TRUE = admin, FALSE = user
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS active_sessions (
    token    VARCHAR(36) NOT NULL PRIMARY KEY,                   -- UUID
    username VARCHAR(20) NOT NULL,
    INDEX idx_sessions_username (username),
    CONSTRAINT fk_sessions_user FOREIGN KEY (username) REFERENCES users (username) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS vehicles (
    license_plate  VARCHAR(7)  NOT NULL PRIMARY KEY,             -- única globalmente
    owner_username VARCHAR(20) NOT NULL,                         -- interno, imutável, nunca exposto
    brand          VARCHAR(20) NOT NULL,
    model          VARCHAR(20) NULL,
    vehicle_type   ENUM('eletrico','combustao') NOT NULL,
    INDEX idx_vehicles_owner (owner_username),
    CONSTRAINT fk_vehicle_owner FOREIGN KEY (owner_username) REFERENCES users (username) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS parking_spots (
    spot_name     VARCHAR(4)  NOT NULL PRIMARY KEY,              -- único (pode ser renomeado pelo admin)
    floor_number  INT         NOT NULL,
    spot_type     ENUM('eletrico','combustao') NOT NULL,
    status        ENUM('disponivel','fora_de_servico','ocupada') NOT NULL DEFAULT 'disponivel',
    license_plate VARCHAR(7)  NULL UNIQUE,                       -- um veículo ocupa no máximo uma vaga
    INDEX idx_spots_busca (status, spot_type, floor_number),
    CONSTRAINT fk_spot_vehicle FOREIGN KEY (license_plate) REFERENCES vehicles (license_plate) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Tickets guardam uma "foto" (placa, vaga, andar, tipo). Sem chave estrangeira de propósito:
-- o ticket arquivado sobrevive a renomeação/exclusão da vaga e do veículo.
CREATE TABLE IF NOT EXISTS tickets (
    ticket_id        CHAR(36)     NOT NULL PRIMARY KEY,          -- UUID
    license_plate    VARCHAR(7)   NOT NULL,
    spot_name        VARCHAR(4)   NOT NULL,
    floor_number     INT          NOT NULL,
    spot_type        VARCHAR(10)  NOT NULL,
    entry_time       VARCHAR(19)  NOT NULL,                      -- ISO 8601: yyyy-MM-ddTHH:mm:ss
    exit_time        VARCHAR(19)  NULL,                          -- NULL enquanto ativo
    duration_minutes INT          NULL,
    amount           DECIMAL(10,2) NULL,
    is_active        BOOLEAN      NOT NULL DEFAULT TRUE,         -- FALSE = ticket arquivado
    INDEX idx_tickets_placa_ativo (license_plate, is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Conta admin inicial (o servidor também a cria/garante ao iniciar):
INSERT INTO users (name, username, password, is_admin)
SELECT 'admin', 'admin', 'Admin123!', TRUE FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM users WHERE username = 'admin');
