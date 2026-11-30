package client.view;

import client.controller.ClientController;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;

/**
 * Admin: lista todos os usuários (readusers), consulta um usuário (getuser), altera o nome,
 * exclui e cadastra. Consultar/excluir outra conta não altera a sessão do admin.
 */
public class UserManagementPanel extends JPanel {

    private final ClientController controller;
    private final Runnable onSessaoExpirada;

    private final DefaultTableModel model;
    private final JTable table;
    private final JTextField txtBusca = new JTextField(14);
    private final JLabel lblInfo = new JLabel(" ", SwingConstants.CENTER);

    public UserManagementPanel(ClientController controller, Runnable onVoltar, Runnable onSessaoExpirada) {
        this.controller = controller;
        this.onSessaoExpirada = onSessaoExpirada;

        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        JLabel titulo = new JLabel("Gerenciamento de Usuários", SwingConstants.CENTER);
        titulo.setFont(new Font("SansSerif", Font.BOLD, 16));

        JButton btnConsultar = new JButton("Consultar");
        JPanel busca = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 2));
        busca.add(new JLabel("Consultar por username:"));
        busca.add(txtBusca);
        busca.add(btnConsultar);

        JPanel norte = new JPanel(new GridLayout(2, 1, 0, 4));
        norte.add(titulo);
        norte.add(busca);
        add(norte, BorderLayout.NORTH);

        model = new DefaultTableModel(new String[]{"Nome", "Usuário", "Perfil"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        table.setRowHeight(24);
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JButton btnAtualizar = new JButton("Atualizar lista");
        JButton btnAlterarNome = new JButton("Alterar Nome");
        JButton btnExcluir = new JButton("Excluir Usuário");
        JButton btnCadastrar = new JButton("Cadastrar Novo Usuário");
        JButton btnVoltar = new JButton("Voltar ao Painel Admin");

        JPanel botoes = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 4));
        botoes.add(btnAtualizar);
        botoes.add(btnAlterarNome);
        botoes.add(btnExcluir);
        botoes.add(btnCadastrar);
        botoes.add(btnVoltar);

        JPanel sul = new JPanel(new GridLayout(2, 1, 0, 4));
        sul.add(lblInfo);
        sul.add(botoes);
        add(sul, BorderLayout.SOUTH);

        btnAtualizar.addActionListener(e -> carregar());
        btnConsultar.addActionListener(e -> consultar());
        txtBusca.addActionListener(e -> consultar());
        btnAlterarNome.addActionListener(e -> alterarNome());
        btnExcluir.addActionListener(e -> excluir());
        btnCadastrar.addActionListener(e -> cadastrar());
        btnVoltar.addActionListener(e -> onVoltar.run());
    }

    public void abrir() {
        txtBusca.setText("");
        model.setRowCount(0);
        carregar();
    }

    private boolean ok(JsonObject resp, String msgSucesso) {
        return ResponseHandler.processarResposta(this, resp, msgSucesso, onSessaoExpirada);
    }

    private void carregar() {
        Async.executar(this, controller::lerUsuarios, resp -> {
            if (!ok(resp, null)) return;
            model.setRowCount(0);
            JsonElement dados = resp.get("data");
            if (dados != null && dados.isJsonArray()) {
                for (JsonElement e : dados.getAsJsonArray()) {
                    JsonObject o = e.getAsJsonObject();
                    model.addRow(new Object[]{JsonUtil.texto(o, "name"), JsonUtil.texto(o, "username"),
                            JsonUtil.texto(o, "role")});
                }
            }
            lblInfo.setText(model.getRowCount() + " usuário(s) cadastrado(s)");
        });
    }

    /** Username (e nome) da linha selecionada, ou null com aviso. */
    private String[] selecionado() {
        int r = table.getSelectedRow();
        if (r < 0) {
            Forms.aviso(this, "Selecione um usuário na tabela.");
            return null;
        }
        int l = table.convertRowIndexToModel(r);
        return new String[]{String.valueOf(model.getValueAt(l, 1)), String.valueOf(model.getValueAt(l, 0))};
    }

    private void consultar() {
        final String username = txtBusca.getText().trim();
        if (username.isEmpty()) {
            Forms.aviso(this, "Informe o username a consultar.");
            return;
        }
        Async.executar(this, () -> controller.buscarUsuario(username), resp -> {
            if (!ok(resp, null)) return;
            JsonObject d = resp.getAsJsonObject("data");
            JOptionPane.showMessageDialog(this,
                    "Nome: " + JsonUtil.texto(d, "name") + "\nUsername: " + JsonUtil.texto(d, "username")
                            + "\nPerfil: " + JsonUtil.texto(d, "role"),
                    "Usuário consultado", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    private void alterarNome() {
        String[] sel = selecionado();
        if (sel == null) return;
        final String alvo = sel[0];
        String novo = JOptionPane.showInputDialog(this, "Novo nome para '" + alvo + "':", sel[1]);
        if (novo == null || novo.trim().isEmpty()) return;
        final String novoNome = novo.trim();

        Async.executar(this, () -> controller.alterarNomeDeUsuario(alvo, novoNome), resp -> {
            if (ok(resp, "Nome atualizado com sucesso!")) carregar();
        });
    }

    private void excluir() {
        String[] sel = selecionado();
        if (sel == null) return;
        final String alvo = sel[0];
        int opcao = JOptionPane.showConfirmDialog(this,
                "Excluir definitivamente o usuário '" + alvo + "' e todos os seus veículos?",
                "Confirmar exclusão", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (opcao != JOptionPane.YES_OPTION) return;

        Async.executar(this, () -> controller.excluirUsuario(alvo), resp -> {
            if (ok(resp, "Usuário excluído com sucesso.")) carregar();
        });
    }

    private void cadastrar() {
        JTextField txtNome = new JTextField();
        JTextField txtUser = new JTextField();
        JPasswordField txtSenha = new JPasswordField();
        JComboBox<String> cmbRole = new JComboBox<>(new String[]{"user", "admin"});

        if (!Forms.mostrar(this, "Cadastrar usuário",
                new String[]{"Nome:", "Username:", "Senha:", "Perfil:"},
                new JComponent[]{txtNome, txtUser, txtSenha, cmbRole})) return;

        final String nome = txtNome.getText().trim();
        final String user = txtUser.getText().trim();
        final String senha = new String(txtSenha.getPassword());
        final String role = (String) cmbRole.getSelectedItem();

        Async.executar(this, () -> controller.cadastrarComRole(nome, user, senha, role), resp -> {
            if (ok(resp, "Usuário cadastrado com sucesso!")) carregar();
        });
    }
}
