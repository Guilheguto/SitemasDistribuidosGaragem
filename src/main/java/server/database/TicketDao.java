package server.database;

import server.model.Ticket;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Tickets. Entrada e saída alteram a vaga e o ticket na MESMA transação:
 * ou os dois mudam, ou nenhum muda.
 * Os horários são guardados como texto ISO 8601 (yyyy-MM-ddTHH:mm:ss), como no protocolo.
 */
public class TicketDao {

    public static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static final String COLUNAS =
            "ticket_id, license_plate, spot_name, floor_number, spot_type, entry_time, exit_time, duration_minutes, amount, is_active";

    /** Ocupa a vaga (se ainda estiver disponível) e grava o ticket ativo. Retorna false se a vaga já não estava livre. */
    public boolean registrarEntrada(Ticket t) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int linhas;
                try (PreparedStatement stmt = conn.prepareStatement(
                        "UPDATE parking_spots SET status = 'ocupada', license_plate = ? " +
                                "WHERE spot_name = ? AND status = 'disponivel'")) {
                    stmt.setString(1, t.getLicensePlate());
                    stmt.setString(2, t.getSpotName());
                    linhas = stmt.executeUpdate();
                }
                if (linhas == 0) {
                    conn.rollback();
                    return false;
                }
                inserir(conn, t);
                conn.commit();
                return true;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    /** Libera a vaga e arquiva o ticket (is_active = false). */
    public boolean registrarSaida(Ticket t) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int linhas;
                try (PreparedStatement stmt = conn.prepareStatement(
                        "UPDATE parking_spots SET status = 'disponivel', license_plate = NULL " +
                                "WHERE spot_name = ? AND license_plate = ?")) {
                    stmt.setString(1, t.getSpotName());
                    stmt.setString(2, t.getLicensePlate());
                    linhas = stmt.executeUpdate();
                }
                if (linhas == 0) {
                    conn.rollback();
                    return false;
                }

                int atualizados;
                try (PreparedStatement stmt = conn.prepareStatement(
                        "UPDATE tickets SET exit_time = ?, duration_minutes = ?, amount = ?, is_active = FALSE " +
                                "WHERE ticket_id = ? AND is_active = TRUE")) {
                    stmt.setString(1, t.getExitTime().format(ISO));
                    stmt.setInt(2, t.getDurationMinutes());
                    stmt.setBigDecimal(3, t.getAmount());
                    stmt.setString(4, t.getTicketId());
                    atualizados = stmt.executeUpdate();
                }
                if (atualizados == 0) inserir(conn, t); // ticket ativo inexistente (dado antigo): registra já arquivado

                conn.commit();
                return true;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public Ticket buscarAtivoPorPlaca(String placa) throws SQLException {
        String sql = "SELECT " + COLUNAS + " FROM tickets WHERE license_plate = ? AND is_active = TRUE LIMIT 1";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, placa);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    private void inserir(Connection conn, Ticket t) throws SQLException {
        String sql = "INSERT INTO tickets (" + COLUNAS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, t.getTicketId());
            stmt.setString(2, t.getLicensePlate());
            stmt.setString(3, t.getSpotName());
            stmt.setInt(4, t.getFloor());
            stmt.setString(5, t.getType());
            stmt.setString(6, t.getEntryTime().format(ISO));
            stmt.setString(7, t.getExitTime() == null ? null : t.getExitTime().format(ISO));
            if (t.getDurationMinutes() == null) stmt.setNull(8, Types.INTEGER); else stmt.setInt(8, t.getDurationMinutes());
            stmt.setBigDecimal(9, t.getAmount());
            stmt.setBoolean(10, t.isActive());
            stmt.executeUpdate();
        }
    }

    private Ticket mapear(ResultSet rs) throws SQLException {
        String saida = rs.getString("exit_time");
        int duracao = rs.getInt("duration_minutes");
        Integer duracaoObj = rs.wasNull() ? null : duracao;
        BigDecimal valor = rs.getBigDecimal("amount");
        return new Ticket(
                rs.getString("ticket_id"), rs.getString("license_plate"), rs.getString("spot_name"),
                rs.getInt("floor_number"), rs.getString("spot_type"),
                LocalDateTime.parse(rs.getString("entry_time")),
                saida == null ? null : LocalDateTime.parse(saida),
                duracaoObj, valor, rs.getBoolean("is_active"));
    }
}
