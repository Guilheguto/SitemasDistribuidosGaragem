package client.view;

import client.controller.ClientController;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;

/** getavailability: quantidade de vagas por andar e por tipo (user e admin). */
public class AvailabilityPanel extends JPanel {

    private final ClientController controller;
    private final Runnable onSessaoExpirada;
    private final DefaultTableModel model;
    private final JLabel lblInfo = new JLabel(" ", SwingConstants.CENTER);
    private final Timer refreshTimer;
    private boolean ativo = false;
    private boolean carregando = false;

    public AvailabilityPanel(ClientController controller, Runnable onVoltar, Runnable onSessaoExpirada) {
        this.controller = controller;
        this.onSessaoExpirada = onSessaoExpirada;

        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(15, 30, 15, 30));

        JLabel titulo = new JLabel("Disponibilidade de Vagas por Andar", SwingConstants.CENTER);
        titulo.setFont(new Font("SansSerif", Font.BOLD, 16));
        add(titulo, BorderLayout.NORTH);

        model = new DefaultTableModel(
                new String[]{"Andar", "Total de vagas", "Disponíveis", "Elétricas livres", "Combustão livres"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
            @Override public Class<?> getColumnClass(int c) { return Integer.class; }
        };
        JTable table = new JTable(model);
        table.setRowHeight(24);
        table.setAutoCreateRowSorter(true);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JButton btnAtualizar = new JButton("Atualizar");
        JButton btnVoltar = new JButton("Voltar");
        btnAtualizar.addActionListener(e -> carregar());
        btnVoltar.addActionListener(e -> {
            parar();
            onVoltar.run();
        });
        JPanel botoes = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 4));
        botoes.add(btnAtualizar);
        botoes.add(btnVoltar);

        JPanel sul = new JPanel(new GridLayout(2, 1, 0, 4));
        sul.add(lblInfo);
        sul.add(botoes);
        add(sul, BorderLayout.SOUTH);

        refreshTimer = new Timer(5000, e -> carregar());
    }

    public void abrir() {
        ativo = true;
        model.setRowCount(0);
        carregar();
        refreshTimer.start();
    }

    public void parar() {
        ativo = false;
        refreshTimer.stop();
    }

    private void carregar() {
        if (carregando || !ativo) return;
        carregando = true;
        Async.executar(this, controller::obterDisponibilidade, resp -> {
            carregando = false;
            if (!ativo) return;
            if (!ResponseHandler.processarResposta(this, resp, null, () -> {
                parar();
                onSessaoExpirada.run();
            })) {
                parar(); // evita repetir o pop-up de erro a cada 5 segundos
                return;
            }
            model.setRowCount(0);
            JsonElement dados = resp.get("data");
            if (dados != null && dados.isJsonArray()) {
                for (JsonElement e : dados.getAsJsonArray()) {
                    JsonObject o = e.getAsJsonObject();
                    model.addRow(new Object[]{JsonUtil.inteiro(o, "floor"), JsonUtil.inteiro(o, "totalSpots"),
                            JsonUtil.inteiro(o, "availableSpots"), JsonUtil.inteiro(o, "availableEletrico"),
                            JsonUtil.inteiro(o, "availableCombustao")});
                }
            }
            String msg = JsonUtil.texto(resp, "message");
            lblInfo.setText(msg == null ? " " : msg);
        }, () -> {
            carregando = false;
            parar();
        });
    }
}
