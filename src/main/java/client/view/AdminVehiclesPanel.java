package client.view;

import client.controller.ClientController;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;

/** Admin: todos os veículos (readvehicles), com localizar, registrar saída e excluir. */
public class AdminVehiclesPanel extends JPanel {

    private final ClientController controller;
    private final Runnable onSessaoExpirada;
    private final DefaultTableModel model;
    private final JTable table;
    private final JLabel lblInfo = new JLabel(" ", SwingConstants.CENTER);

    public AdminVehiclesPanel(ClientController controller, Runnable onVoltar, Runnable onSessaoExpirada) {
        this.controller = controller;
        this.onSessaoExpirada = onSessaoExpirada;

        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        JLabel titulo = new JLabel("Veículos Cadastrados (todos os usuários)", SwingConstants.CENTER);
        titulo.setFont(new Font("SansSerif", Font.BOLD, 16));
        add(titulo, BorderLayout.NORTH);

        model = new DefaultTableModel(new String[]{"Placa", "Marca", "Modelo", "Tipo"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        table.setRowHeight(24);
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JButton btnAtualizar = new JButton("Atualizar");
        JButton btnLocalizar = new JButton("Localizar");
        JButton btnSaida = new JButton("Registrar Saída");
        JButton btnExcluir = new JButton("Excluir Veículo");
        JButton btnVoltar = new JButton("Voltar");

        JPanel botoes = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 4));
        botoes.add(btnAtualizar);
        botoes.add(btnLocalizar);
        botoes.add(btnSaida);
        botoes.add(btnExcluir);
        botoes.add(btnVoltar);

        JPanel sul = new JPanel(new GridLayout(2, 1, 0, 4));
        sul.add(lblInfo);
        sul.add(botoes);
        add(sul, BorderLayout.SOUTH);

        btnAtualizar.addActionListener(e -> carregar());
        btnLocalizar.addActionListener(e -> {
            String p = placaSelecionada();
            if (p != null) VehicleActions.localizar(this, controller, p, onSessaoExpirada);
        });
        btnSaida.addActionListener(e -> {
            String p = placaSelecionada();
            if (p != null) VehicleActions.sair(this, controller, p, onSessaoExpirada, this::carregar);
        });
        btnExcluir.addActionListener(e -> excluir());
        btnVoltar.addActionListener(e -> onVoltar.run());
    }

    public void abrir() {
        model.setRowCount(0);
        carregar();
    }

    private boolean ok(JsonObject resp, String msgSucesso) {
        return ResponseHandler.processarResposta(this, resp, msgSucesso, onSessaoExpirada);
    }

    private String placaSelecionada() {
        int r = table.getSelectedRow();
        if (r < 0) {
            Forms.aviso(this, "Selecione um veículo na tabela.");
            return null;
        }
        return String.valueOf(model.getValueAt(table.convertRowIndexToModel(r), 0));
    }

    private void carregar() {
        Async.executar(this, controller::lerVeiculos, resp -> {
            if (!ok(resp, null)) return;
            model.setRowCount(0);
            JsonElement dados = resp.get("data");
            if (dados != null && dados.isJsonArray()) {
                for (JsonElement e : dados.getAsJsonArray()) {
                    JsonObject o = e.getAsJsonObject();
                    String modelo = JsonUtil.texto(o, "model");
                    model.addRow(new Object[]{JsonUtil.texto(o, "licensePlate"), JsonUtil.texto(o, "brand"),
                            modelo == null ? "-" : modelo, JsonUtil.texto(o, "type")});
                }
            }
            lblInfo.setText(model.getRowCount() + " veículo(s) cadastrado(s)");
        });
    }

    private void excluir() {
        final String placa = placaSelecionada();
        if (placa == null) return;
        int opcao = JOptionPane.showConfirmDialog(this, "Excluir o veículo " + placa + "?",
                "Confirmar exclusão", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (opcao != JOptionPane.YES_OPTION) return;

        Async.executar(this, () -> controller.removerVeiculo(placa), resp -> {
            if (ok(resp, "Veículo removido com sucesso!")) carregar();
        });
    }
}
