package server;

import server.database.DatabaseInitializer;
import server.network.ClientHandler;
import server.service.RequestRouter;
import server.service.SessionManager;
import server.util.ServerLog;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.sql.SQLException;
import java.util.List;

/**
 * Tela do servidor:
 *  - campo para a porta e botão iniciar/parar;
 *  - aba "Logs": requisições e respostas em tempo real;
 *  - aba "Usuários logados": painel atualizado em tempo real (uma linha por token válido).
 */
public class ServerFrame extends JFrame {

    private static final int PORTA_MINIMA = 20000;
    private static final int PORTA_MAXIMA = 25000;

    private final JTextField txtPorta = new JTextField("20000", 6);
    private final JButton btnIniciar = new JButton("Iniciar servidor");
    private final JLabel lblStatus = new JLabel("Servidor parado");
    private final JTextArea txtLog = new JTextArea();

    private final DefaultTableModel modeloSessoes = new DefaultTableModel(
            new String[]{"Usuário", "Perfil", "Token", "Login em"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JLabel lblLogados = new JLabel("Usuários logados: 0  |  Tokens ativos: 0");

    private volatile ServerSocket serverSocket;
    private volatile SessionManager sessoes;

    public ServerFrame(String portaInicial) {
        super("Sistema Distribuído - Servidor");
        setSize(920, 600);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);

        if (portaInicial != null) txtPorta.setText(portaInicial);

        JPanel topo = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        topo.add(new JLabel("Porta (20000 a 25000):"));
        topo.add(txtPorta);
        topo.add(btnIniciar);
        topo.add(lblStatus);

        JTabbedPane abas = new JTabbedPane();
        abas.addTab("Logs (requisições e respostas)", criarAbaLogs());
        abas.addTab("Usuários logados", criarAbaSessoes());

        setLayout(new BorderLayout());
        add(topo, BorderLayout.NORTH);
        add(abas, BorderLayout.CENTER);

        ServerLog.definirOuvinte(msg -> SwingUtilities.invokeLater(() -> {
            txtLog.append(msg + "\n");
            txtLog.setCaretPosition(txtLog.getDocument().getLength());
        }));

        btnIniciar.addActionListener(e -> {
            if (serverSocket == null) iniciar(); else parar();
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                parar();
                dispose();
                System.exit(0);
            }
        });
    }

    private JPanel criarAbaLogs() {
        txtLog.setEditable(false);
        txtLog.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        txtLog.setLineWrap(true);

        JButton btnLimpar = new JButton("Limpar log");
        btnLimpar.addActionListener(e -> txtLog.setText(""));
        JPanel sul = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        sul.add(btnLimpar);

        JPanel painel = new JPanel(new BorderLayout());
        painel.add(new JScrollPane(txtLog), BorderLayout.CENTER);
        painel.add(sul, BorderLayout.SOUTH);
        return painel;
    }

    private JPanel criarAbaSessoes() {
        JTable tabela = new JTable(modeloSessoes);
        tabela.setRowHeight(24);
        tabela.getColumnModel().getColumn(2).setPreferredWidth(320);

        lblLogados.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        lblLogados.setFont(lblLogados.getFont().deriveFont(Font.BOLD));

        JPanel painel = new JPanel(new BorderLayout());
        painel.add(lblLogados, BorderLayout.NORTH);
        painel.add(new JScrollPane(tabela), BorderLayout.CENTER);
        return painel;
    }

    /** Redesenha o painel a partir das sessões (token válido) atuais. Pode ser chamado de qualquer thread. */
    private void atualizarSessoes() {
        SessionManager sm = sessoes;
        final List<SessionManager.Sessao> lista = sm == null ? java.util.Collections.<SessionManager.Sessao>emptyList() : sm.listar();
        SwingUtilities.invokeLater(() -> {
            modeloSessoes.setRowCount(0);
            java.util.Set<String> usuarios = new java.util.HashSet<>();
            for (SessionManager.Sessao s : lista) {
                modeloSessoes.addRow(new Object[]{s.username, s.role, s.token, s.loginTime});
                usuarios.add(s.username);
            }
            lblLogados.setText("Usuários logados: " + usuarios.size() + "  |  Tokens ativos: " + lista.size());
        });
    }

    private void iniciar() {
        int porta;
        try {
            porta = Integer.parseInt(txtPorta.getText().trim());
        } catch (NumberFormatException e) {
            erro("Informe apenas números inteiros entre " + PORTA_MINIMA + " e " + PORTA_MAXIMA + ".");
            return;
        }
        if (porta < PORTA_MINIMA || porta > PORTA_MAXIMA) {
            erro("Porta inválida! Use um valor entre " + PORTA_MINIMA + " e " + PORTA_MAXIMA + ".");
            return;
        }

        try {
            DatabaseInitializer.inicializar(); // cria o que faltar no banco e a conta admin inicial
        } catch (SQLException e) {
            erro("Não foi possível preparar o banco de dados:\n" + e.getMessage());
            return;
        }

        final ServerSocket ss;
        try {
            ss = new ServerSocket(porta);
        } catch (IOException e) {
            erro("Não foi possível abrir a porta " + porta + ":\n" + e.getMessage());
            return;
        }
        serverSocket = ss;

        final RequestRouter router = new RequestRouter();
        sessoes = router.getSessoes();
        sessoes.setOuvinte(this::atualizarSessoes); // login, logout e exclusão de conta atualizam o painel na hora
        atualizarSessoes();

        Thread aceitador = new Thread(() -> {
            while (!ss.isClosed()) {
                try {
                    Socket cliente = ss.accept();
                    new Thread(new ClientHandler(cliente, router)).start();
                } catch (IOException e) {
                    if (!ss.isClosed()) ServerLog.log("[Servidor] Erro ao aceitar conexão: " + e.getMessage());
                }
            }
        }, "aceitador-de-conexoes");
        aceitador.setDaemon(true);
        aceitador.start();

        ServerLog.log("Servidor iniciado na porta " + porta);
        lblStatus.setText("Ouvindo na porta " + porta);
        btnIniciar.setText("Parar servidor");
        txtPorta.setEnabled(false);
    }

    private void parar() {
        ServerSocket ss = serverSocket;
        if (ss == null) return;
        serverSocket = null;
        try {
            ss.close();
        } catch (IOException ignored) {}
        sessoes = null;
        atualizarSessoes();
        ServerLog.log("Servidor encerrado");
        lblStatus.setText("Servidor parado");
        btnIniciar.setText("Iniciar servidor");
        txtPorta.setEnabled(true);
    }

    private void erro(String mensagem) {
        JOptionPane.showMessageDialog(this, mensagem, "Erro", JOptionPane.ERROR_MESSAGE);
    }
}
