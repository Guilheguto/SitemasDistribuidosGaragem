package server.database;

import server.model.User;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Prepara o banco: cria as tabelas que faltarem (com chaves estrangeiras quando o banco permitir),
 * garante colunas, migra dados da EP2 e cria a conta admin inicial.
 * Pode ser executado várias vezes sem efeito colateral.
 */
public final class DatabaseInitializer {

    private static final String MOTOR = " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";

    private DatabaseInitializer() {}

    public static void inicializar() throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection();
             Statement st = conn.createStatement()) {

            st.executeUpdate("CREATE TABLE IF NOT EXISTS users (" +
                    "name VARCHAR(60) NOT NULL, " +
                    "username VARCHAR(20) NOT NULL PRIMARY KEY, " +
                    "password VARCHAR(255) NOT NULL, " +
                    "creation_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "is_admin BOOLEAN NOT NULL DEFAULT FALSE)" + MOTOR);
            garantirColuna(conn, "users", "is_admin", "BOOLEAN NOT NULL DEFAULT FALSE");

            criarTabela(st,
                    "CREATE TABLE IF NOT EXISTS active_sessions (" +
                            "token VARCHAR(36) NOT NULL PRIMARY KEY, " +
                            "username VARCHAR(20) NOT NULL, " +
                            "INDEX idx_sessions_username (username), " +
                            "CONSTRAINT fk_sessions_user FOREIGN KEY (username) REFERENCES users (username) ON DELETE CASCADE)" + MOTOR,
                    "CREATE TABLE IF NOT EXISTS active_sessions (" +
                            "token VARCHAR(36) NOT NULL PRIMARY KEY, " +
                            "username VARCHAR(20) NOT NULL, " +
                            "INDEX idx_sessions_username (username))" + MOTOR);

            criarTabela(st,
                    "CREATE TABLE IF NOT EXISTS vehicles (" +
                            "license_plate VARCHAR(7) NOT NULL PRIMARY KEY, " +
                            "owner_username VARCHAR(20) NOT NULL, " +
                            "brand VARCHAR(20) NOT NULL, " +
                            "model VARCHAR(20) NULL, " +
                            "vehicle_type ENUM('eletrico','combustao') NOT NULL, " +
                            "INDEX idx_vehicles_owner (owner_username), " +
                            "CONSTRAINT fk_vehicle_owner FOREIGN KEY (owner_username) REFERENCES users (username) ON DELETE CASCADE)" + MOTOR,
                    "CREATE TABLE IF NOT EXISTS vehicles (" +
                            "license_plate VARCHAR(7) NOT NULL PRIMARY KEY, " +
                            "owner_username VARCHAR(20) NOT NULL, " +
                            "brand VARCHAR(20) NOT NULL, " +
                            "model VARCHAR(20) NULL, " +
                            "vehicle_type VARCHAR(10) NOT NULL, " +
                            "INDEX idx_vehicles_owner (owner_username))" + MOTOR);

            criarTabela(st,
                    "CREATE TABLE IF NOT EXISTS parking_spots (" +
                            "spot_name VARCHAR(4) NOT NULL PRIMARY KEY, " +
                            "floor_number INT NOT NULL, " +
                            "spot_type ENUM('eletrico','combustao') NOT NULL, " +
                            "status ENUM('disponivel','fora_de_servico','ocupada') NOT NULL DEFAULT 'disponivel', " +
                            "license_plate VARCHAR(7) NULL UNIQUE, " +
                            "INDEX idx_spots_busca (status, spot_type, floor_number), " +
                            "CONSTRAINT fk_spot_vehicle FOREIGN KEY (license_plate) REFERENCES vehicles (license_plate) ON DELETE RESTRICT)" + MOTOR,
                    "CREATE TABLE IF NOT EXISTS parking_spots (" +
                            "spot_name VARCHAR(4) NOT NULL PRIMARY KEY, " +
                            "floor_number INT NOT NULL, " +
                            "spot_type VARCHAR(10) NOT NULL, " +
                            "status VARCHAR(20) NOT NULL DEFAULT 'disponivel', " +
                            "license_plate VARCHAR(7) NULL UNIQUE)" + MOTOR);

            // Tickets guardam uma "foto" (placa, vaga, andar, tipo): sem chave estrangeira de propósito,
            // pois o ticket arquivado deve sobreviver à exclusão do veículo/da vaga e a renomeações.
            st.executeUpdate("CREATE TABLE IF NOT EXISTS tickets (" +
                    "ticket_id CHAR(36) NOT NULL PRIMARY KEY, " +
                    "license_plate VARCHAR(7) NOT NULL, " +
                    "spot_name VARCHAR(4) NOT NULL, " +
                    "floor_number INT NOT NULL, " +
                    "spot_type VARCHAR(10) NOT NULL, " +
                    "entry_time VARCHAR(19) NOT NULL, " +       // ISO 8601: yyyy-MM-ddTHH:mm:ss
                    "exit_time VARCHAR(19) NULL, " +
                    "duration_minutes INT NULL, " +
                    "amount DECIMAL(10,2) NULL, " +
                    "is_active BOOLEAN NOT NULL DEFAULT TRUE, " +
                    "INDEX idx_tickets_placa_ativo (license_plate, is_active))" + MOTOR);

            // Migração da EP2: vaga ocupada sem ticket ativo ganha um ticket ativo.
            st.executeUpdate("INSERT INTO tickets (ticket_id, license_plate, spot_name, floor_number, spot_type, entry_time, is_active) " +
                    "SELECT UUID(), s.license_plate, s.spot_name, s.floor_number, s.spot_type, " +
                    "DATE_FORMAT(NOW(), '%Y-%m-%dT%H:%i:%s'), TRUE " +
                    "FROM parking_spots s WHERE s.status = 'ocupada' AND s.license_plate IS NOT NULL " +
                    "AND NOT EXISTS (SELECT 1 FROM tickets t WHERE t.license_plate = s.license_plate AND t.is_active = TRUE)");
        }

        UserDao userDao = new UserDao();
        userDao.limparSessoes(); // tokens ficam em memória: não sobrevivem a um reinício
        if (!userDao.usernameExiste("admin")) {
            userDao.cadastrarUsuario(new User("admin", "admin", "Admin123!", User.ROLE_ADMIN));
        } else {
            userDao.definirAdmin("admin");
        }
    }

    /** Tenta criar com chaves estrangeiras; se o banco existente não permitir, cria sem elas. */
    private static void criarTabela(Statement st, String comChaves, String semChaves) throws SQLException {
        try {
            st.executeUpdate(comChaves);
        } catch (SQLException e) {
            System.err.println("[BANCO] Criando tabela sem chave estrangeira: " + e.getMessage());
            st.executeUpdate(semChaves);
        }
    }

    private static void garantirColuna(Connection conn, String tabela, String coluna, String definicao) throws SQLException {
        DatabaseMetaData meta = conn.getMetaData();
        try (ResultSet rs = meta.getColumns(conn.getCatalog(), null, tabela, coluna)) {
            if (rs.next()) return;
        }
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("ALTER TABLE " + tabela + " ADD COLUMN " + coluna + " " + definicao);
        }
    }
}
