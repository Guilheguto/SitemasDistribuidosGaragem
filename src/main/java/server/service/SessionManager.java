package server.service;

import server.database.UserDao;
import server.model.User;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tokens ativos (memória) sincronizados com a tabela active_sessions.
 * Avisa um ouvinte a cada mudança: é isso que mantém o painel "usuários logados" do servidor em tempo real.
 */
public class SessionManager {

    /** Uma sessão ativa (um token). */
    public static class Sessao {
        public final String token;
        public final String username;
        public final String role;
        public final String loginTime;

        Sessao(String token, String username, String role, String loginTime) {
            this.token = token;
            this.username = username;
            this.role = role;
            this.loginTime = loginTime;
        }
    }

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final Map<String, Sessao> sessoes = new ConcurrentHashMap<>();
    private final UserDao userDao;
    private volatile Runnable ouvinte;

    public SessionManager(UserDao userDao) {
        this.userDao = userDao;
    }

    public void setOuvinte(Runnable ouvinte) {
        this.ouvinte = ouvinte;
    }

    private void notificar() {
        Runnable o = ouvinte;
        if (o != null) o.run();
    }

    public String criar(String username) throws SQLException {
        String token = UUID.randomUUID().toString();
        userDao.registrarSessao(username, token);

        User u = userDao.buscarPorUsername(username);
        String role = u != null ? u.getRole() : User.ROLE_USER;
        sessoes.put(token, new Sessao(token, username, role, LocalDateTime.now().format(HORA)));
        notificar();
        return token;
    }

    /** Username dono do token, ou null se inválido/encerrado. */
    public String usernameDoToken(String token) {
        if (token == null) return null;
        Sessao s = sessoes.get(token);
        return s == null ? null : s.username;
    }

    /** Encerra o token; devolve o username ou null se o token não existia. */
    public String encerrar(String token) {
        Sessao s = sessoes.remove(token);
        if (s == null) return null;
        userDao.encerrarSessao(token);
        notificar();
        return s.username;
    }

    /** Invalida todas as sessões de uma conta (ex.: conta excluída). */
    public void encerrarDoUsuario(String username) {
        sessoes.values().removeIf(s -> s.username.equals(username));
        userDao.encerrarSessoesDoUsuario(username);
        notificar();
    }

    public int total() {
        return sessoes.size();
    }

    /** Cópia das sessões ativas, ordenada por usuário. */
    public List<Sessao> listar() {
        List<Sessao> lista = new ArrayList<>(sessoes.values());
        lista.sort(Comparator.comparing((Sessao s) -> s.username).thenComparing(s -> s.loginTime));
        return lista;
    }

    public TreeSet<String> usuariosLogados() {
        TreeSet<String> nomes = new TreeSet<>();
        for (Sessao s : sessoes.values()) nomes.add(s.username);
        return nomes;
    }
}
