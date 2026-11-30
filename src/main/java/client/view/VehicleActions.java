package client.view;

import client.controller.ClientController;
import com.google.gson.JsonObject;

import javax.swing.*;
import java.awt.Component;
import java.util.Locale;

/** Ações de estacionamento reutilizadas por várias telas: entrar, sair e localizar um veículo. */
final class VehicleActions {
    private VehicleActions() {}

    /** Pergunta a placa ao usuário; devolve null se cancelar. */
    static String pedirPlaca(Component parent, String titulo) {
        String placa = JOptionPane.showInputDialog(parent, "Placa do veículo (7 caracteres):", titulo,
                JOptionPane.QUESTION_MESSAGE);
        if (placa == null || placa.trim().isEmpty()) return null;
        return placa.trim();
    }

    /** entervehicle: o servidor escolhe a vaga e devolve o ticket. */
    static void entrar(Component parent, ClientController c, String placa, Runnable onSessaoExpirada, Runnable aposSucesso) {
        Async.executar(parent, () -> c.entrarComVeiculo(placa), resp -> {
            if (!ResponseHandler.processarResposta(parent, resp, null, onSessaoExpirada)) return;
            JsonObject d = resp.getAsJsonObject("data");
            String entrada = JsonUtil.texto(d, "entryTime");
            JOptionPane.showMessageDialog(parent,
                    "Entrada registrada com sucesso!\n\n"
                            + "Ticket: " + JsonUtil.texto(d, "ticketId") + "\n"
                            + "Placa: " + JsonUtil.texto(d, "licensePlate") + "\n"
                            + "Vaga: " + JsonUtil.texto(d, "spotName") + " (andar " + JsonUtil.inteiro(d, "floor")
                            + ", " + JsonUtil.texto(d, "type") + ")\n"
                            + "Data de entrada: " + Datas.data(entrada) + "\n"
                            + "Hora de entrada: " + Datas.hora(entrada),
                    "Ticket de entrada", JOptionPane.INFORMATION_MESSAGE);
            aposSucesso.run();
        });
    }

    /** exitvehicle: pede o tempo de permanência (minutos) e mostra o resumo com a taxa. */
    static void sair(Component parent, ClientController c, String placa, Runnable onSessaoExpirada, Runnable aposSucesso) {
        String texto = JOptionPane.showInputDialog(parent,
                "Tempo de permanência do veículo " + placa + " (minutos inteiros):", "Registrar saída",
                JOptionPane.QUESTION_MESSAGE);
        if (texto == null) return;
        final Integer minutos = Forms.inteiro(texto);
        if (minutos == null || minutos <= 0) {
            Forms.aviso(parent, "Informe um número inteiro de minutos maior que zero.");
            return;
        }

        Async.executar(parent, () -> c.sairComVeiculo(placa, minutos), resp -> {
            if (!ResponseHandler.processarResposta(parent, resp, null, onSessaoExpirada)) return;
            JsonObject d = resp.getAsJsonObject("data");
            String entrada = JsonUtil.texto(d, "entryTime");
            String saida = JsonUtil.texto(d, "exitTime");
            Double valor = JsonUtil.decimal(d, "amount");
            JOptionPane.showMessageDialog(parent,
                    "Saída registrada com sucesso!\n\n"
                            + "Ticket: " + JsonUtil.texto(d, "ticketId") + "\n"
                            + "Placa: " + JsonUtil.texto(d, "licensePlate") + "\n"
                            + "Vaga: " + JsonUtil.texto(d, "spotName") + " (andar " + JsonUtil.inteiro(d, "floor") + ")\n"
                            + "Entrada: " + Datas.data(entrada) + " às " + Datas.hora(entrada) + "\n"
                            + "Saída: " + Datas.data(saida) + " às " + Datas.hora(saida) + "\n"
                            + "Permanência: " + JsonUtil.inteiro(d, "durationMinutes") + " minuto(s)\n"
                            + "Valor a pagar: " + (valor == null ? "-" : String.format(Locale.forLanguageTag("pt-BR"), "R$ %.2f", valor)),
                    "Resumo da saída", JOptionPane.INFORMATION_MESSAGE);
            aposSucesso.run();
        });
    }

    /** findvehicle: vaga atual do veículo e horário de entrada do ticket ativo. */
    static void localizar(Component parent, ClientController c, String placa, Runnable onSessaoExpirada) {
        Async.executar(parent, () -> c.localizarVeiculo(placa), resp -> {
            if (!ResponseHandler.processarResposta(parent, resp, null, onSessaoExpirada)) return;
            JsonObject d = resp.getAsJsonObject("data");
            String entrada = JsonUtil.texto(d, "entryTime");
            JOptionPane.showMessageDialog(parent,
                    "Placa: " + placa + "\n"
                            + "Andar: " + JsonUtil.inteiro(d, "floor") + "\n"
                            + "Vaga: " + JsonUtil.texto(d, "spotName") + "\n"
                            + "Status: " + JsonUtil.texto(d, "status") + "\n"
                            + "Ticket: " + JsonUtil.texto(d, "ticketId") + "\n"
                            + "Entrada: " + Datas.data(entrada) + " às " + Datas.hora(entrada),
                    "Veículo localizado", JOptionPane.INFORMATION_MESSAGE);
        });
    }
}
