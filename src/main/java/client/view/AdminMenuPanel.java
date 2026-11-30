package client.view;

import javax.swing.*;
import java.awt.*;

public class AdminMenuPanel extends JPanel {

    public AdminMenuPanel(Runnable onUsuarios, Runnable onVeiculos, Runnable onVagas, Runnable onDisponibilidade,
                          Runnable onLocalizarVeiculo, Runnable onStatusUsuarios, Runnable onVoltar) {
        setLayout(new BorderLayout(15, 15));
        setBorder(BorderFactory.createEmptyBorder(20, 40, 20, 40));

        JLabel lblTitulo = new JLabel("Painel de Administração", SwingConstants.CENTER);
        lblTitulo.setFont(new Font("SansSerif", Font.BOLD, 18));
        add(lblTitulo, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(6, 1, 8, 8));
        grid.add(botao("1. Gerenciar Usuários (listar, consultar, alterar nome, excluir, cadastrar)", onUsuarios));
        grid.add(botao("2. Veículos Cadastrados (listar todos, localizar, registrar saída, excluir)", onVeiculos));
        grid.add(botao("3. Gerenciar Vagas (criar, listar, alterar, excluir)", onVagas));
        grid.add(botao("4. Disponibilidade de Vagas por Andar", onDisponibilidade));
        grid.add(botao("5. Localizar Veículo pela Placa", onLocalizarVeiculo));
        grid.add(botao("6. Status Online/Offline dos Usuários (extra, só no nosso servidor)", onStatusUsuarios));
        add(grid, BorderLayout.CENTER);

        JButton btnVoltar = new JButton("Voltar ao Menu Principal");
        btnVoltar.addActionListener(e -> onVoltar.run());
        JPanel sul = new JPanel(new FlowLayout(FlowLayout.CENTER));
        sul.add(btnVoltar);
        add(sul, BorderLayout.SOUTH);
    }

    private JButton botao(String texto, Runnable acao) {
        JButton b = new JButton(texto);
        b.addActionListener(e -> acao.run());
        return b;
    }
}
