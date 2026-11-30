package server.service;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import server.database.SpotDao;
import server.database.TicketDao;
import server.database.VehicleDao;
import server.model.ParkingSpot;
import server.model.Ticket;
import server.model.Vehicle;
import server.util.ServerLog;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;

/** Operações do estacionamento: disponibilidade, entrada, saída (com tarifa) e localização. */
public class ParkingService {

    private static final String MSG_JA_ESTACIONADO = "O veículo já está estacionado.";
    private static final String MSG_LOTADO = "Estacionamento lotado. Não há vagas disponíveis no momento.";
    private static final String MSG_SEM_ELETRICA = "Não há vagas disponíveis para veículos elétricos.";
    private static final String MSG_SEM_COMBUSTAO = "Não há vagas disponíveis para veículos a combustão.";
    private static final String MSG_TEMPO_INVALIDO =
            "Tempo de permanência inválido. Informe um valor em minutos maior que zero.";

    /**
     * Ordem de escolha da vaga:
     * 1º menor andar; 2º letras em ordem alfabética (A < B, AAA < AAB); 3º menor número (AAA1 < AAA2).
     */
    static final Comparator<ParkingSpot> ORDEM_DE_ESCOLHA = (a, b) -> {
        int c = Integer.compare(a.getFloor(), b.getFloor());
        if (c != 0) return c;
        c = letras(a.getSpotName()).compareToIgnoreCase(letras(b.getSpotName()));
        if (c != 0) return c;
        c = Long.compare(numero(a.getSpotName()), numero(b.getSpotName()));
        if (c != 0) return c;
        return a.getSpotName().compareTo(b.getSpotName());
    };

    private final AuthService auth;
    private final VehicleDao vehicleDao = new VehicleDao();
    private final SpotDao spotDao = new SpotDao();
    private final TicketDao ticketDao = new TicketDao();

    public ParkingService(AuthService auth) {
        this.auth = auth;
    }

    // ------------------------ getavailability ------------------------

    /** Vagas por andar: total (disponível + ocupada + fora de serviço) e disponíveis por tipo. */
    public JsonObject disponibilidade(JsonObject data) throws RespostaException, SQLException {
        auth.autenticar(data);

        List<ParkingSpot> vagas = spotDao.listar();
        TreeMap<Integer, int[]> porAndar = new TreeMap<>(); // [total, disponíveis, elétricas, combustão]
        int totalDisponiveis = 0;
        for (ParkingSpot v : vagas) {
            int[] c = porAndar.computeIfAbsent(v.getFloor(), k -> new int[4]);
            c[0]++;
            if (ParkingSpot.DISPONIVEL.equals(v.getStatus())) {
                c[1]++;
                totalDisponiveis++;
                if ("eletrico".equals(v.getType())) c[2]++; else c[3]++;
            }
        }

        JsonArray lista = new JsonArray();
        for (java.util.Map.Entry<Integer, int[]> e : porAndar.entrySet()) {
            int[] c = e.getValue();
            JsonObject o = new JsonObject();
            o.addProperty("floor", e.getKey());
            o.addProperty("totalSpots", c[0]);
            o.addProperty("availableSpots", c[1]);
            o.addProperty("availableEletrico", c[2]);
            o.addProperty("availableCombustao", c[3]);
            lista.add(o);
        }

        String mensagem = vagas.isEmpty() ? "Nenhuma vaga cadastrada."
                : totalDisponiveis == 0 ? "Não há vagas disponíveis no momento."
                : "Vagas obtidas com sucesso";
        return Resp.criar(200, mensagem, lista);
    }

    // ------------------------ entervehicle ------------------------

    /** entervehicle (somente user): escolhe a primeira vaga disponível do mesmo tipo do veículo e gera o ticket. */
    public JsonObject entrar(JsonObject data) throws RespostaException, SQLException {
        AuthContext ctx = auth.autenticar(data);
        auth.exigirUsuarioComum(ctx);

        String placa = lerPlaca(data);
        Vehicle veiculo = buscarVisivel(ctx, placa);

        if (spotDao.buscarPorPlaca(veiculo.getLicensePlate()) != null) {
            throw new RespostaException(409, MSG_JA_ESTACIONADO);
        }

        ParkingSpot escolhida = null;
        boolean existeAlgumaLivre = false;
        for (ParkingSpot v : spotDao.listar()) {
            if (!ParkingSpot.DISPONIVEL.equals(v.getStatus())) continue;
            existeAlgumaLivre = true;
            if (v.getType().equals(veiculo.getType())
                    && (escolhida == null || ORDEM_DE_ESCOLHA.compare(v, escolhida) < 0)) {
                escolhida = v;
            }
        }
        if (escolhida == null) {
            if (!existeAlgumaLivre) throw new RespostaException(409, MSG_LOTADO);
            throw new RespostaException(409, "eletrico".equals(veiculo.getType()) ? MSG_SEM_ELETRICA : MSG_SEM_COMBUSTAO);
        }

        Ticket ticket = new Ticket(UUID.randomUUID().toString(), veiculo.getLicensePlate(), escolhida.getSpotName(),
                escolhida.getFloor(), escolhida.getType(), agora(), null, null, null, true);

        if (!ticketDao.registrarEntrada(ticket)) {
            throw new RespostaException(409, MSG_LOTADO); // a vaga foi tomada no meio do caminho
        }
        ServerLog.log("[Servidor] Entrada: " + ticket.getLicensePlate() + " -> vaga " + ticket.getSpotName()
                + " (andar " + ticket.getFloor() + "), ticket " + ticket.getTicketId());

        JsonObject d = new JsonObject();
        d.addProperty("ticketId", ticket.getTicketId());
        d.addProperty("licensePlate", ticket.getLicensePlate());
        d.addProperty("spotName", ticket.getSpotName());
        d.addProperty("floor", ticket.getFloor());
        d.addProperty("type", ticket.getType());
        d.addProperty("entryTime", ticket.getEntryTime().format(TicketDao.ISO));
        return Resp.criar(201, "Entrada registrada com sucesso", d);
    }

    // ------------------------ exitvehicle ------------------------

    /**
     * exitvehicle (user: só os seus; admin: qualquer um).
     * exitTime = entryTime + durationMinutes. Libera a vaga e arquiva o ticket.
     */
    public JsonObject sair(JsonObject data) throws RespostaException, SQLException {
        AuthContext ctx = auth.autenticar(data);

        String placa = lerPlaca(data);
        Integer minutos = JsonUtil.inteiro(data, "durationMinutes");
        if (minutos == null) throw Resp.camposInvalidos();
        if (minutos <= 0) throw new RespostaException(400, MSG_TEMPO_INVALIDO);

        Vehicle veiculo = buscarVisivel(ctx, placa);
        ParkingSpot vaga = spotDao.buscarPorPlaca(veiculo.getLicensePlate());
        if (vaga == null) throw new RespostaException(404, Resp.MSG_NAO_ESTACIONADO);

        Ticket ticket = ticketDao.buscarAtivoPorPlaca(veiculo.getLicensePlate());
        if (ticket == null) { // dado antigo sem ticket: cria um já coerente com a permanência informada
            ticket = new Ticket(UUID.randomUUID().toString(), veiculo.getLicensePlate(), vaga.getSpotName(),
                    vaga.getFloor(), vaga.getType(), agora().minusMinutes(minutos), null, null, null, true);
        }

        LocalDateTime saida = ticket.getEntryTime().plusMinutes(minutos);
        ticket.encerrar(saida, minutos, calcularTaxa(minutos));

        if (!ticketDao.registrarSaida(ticket)) {
            throw new RespostaException(404, Resp.MSG_NAO_ESTACIONADO);
        }
        ServerLog.log("[Servidor] Saída: " + ticket.getLicensePlate() + " da vaga " + ticket.getSpotName()
                + " (" + minutos + " min, R$ " + ticket.getAmount() + ")");

        JsonObject d = new JsonObject();
        d.addProperty("ticketId", ticket.getTicketId());
        d.addProperty("licensePlate", ticket.getLicensePlate());
        d.addProperty("spotName", ticket.getSpotName());
        d.addProperty("floor", ticket.getFloor());
        d.addProperty("entryTime", ticket.getEntryTime().format(TicketDao.ISO));
        d.addProperty("exitTime", ticket.getExitTime().format(TicketDao.ISO));
        d.addProperty("durationMinutes", ticket.getDurationMinutes());
        d.addProperty("amount", ticket.getAmount()); // BigDecimal com 2 casas: 10.00
        return Resp.criar(200, "Saída registrada com sucesso", d);
    }

    /**
     * Tarifa: até 15 min = R$ 0,00; a partir de 16 min cobra R$ 5,00 por hora iniciada
     * (16 -> 1h = 5,00 | 60 -> 1h = 5,00 | 70 -> 2h = 10,00 | 181 -> 4h = 20,00).
     */
    static BigDecimal calcularTaxa(int minutos) {
        if (minutos <= 15) return new BigDecimal("0.00");
        int horas = (minutos + 59) / 60;
        return new BigDecimal("5.00").multiply(BigDecimal.valueOf(horas));
    }

    // ------------------------ findvehicle ------------------------

    /** findvehicle (user: só os seus; admin: qualquer um): vaga e ticket ativo do veículo. */
    public JsonObject localizar(JsonObject data) throws RespostaException, SQLException {
        AuthContext ctx = auth.autenticar(data);

        String placa = lerPlaca(data);
        Vehicle veiculo = buscarVisivel(ctx, placa);

        ParkingSpot vaga = spotDao.buscarPorPlaca(veiculo.getLicensePlate());
        if (vaga == null) throw new RespostaException(404, Resp.MSG_NAO_ESTACIONADO);

        Ticket ticket = ticketDao.buscarAtivoPorPlaca(veiculo.getLicensePlate());

        JsonObject d = new JsonObject();
        d.addProperty("floor", vaga.getFloor());
        d.addProperty("spotName", vaga.getSpotName());
        d.addProperty("status", vaga.getStatus());
        d.addProperty("ticketId", ticket == null ? null : ticket.getTicketId());
        d.addProperty("entryTime", ticket == null ? null : ticket.getEntryTime().format(TicketDao.ISO));
        return Resp.criar(200, "Veículo localizado com sucesso", d);
    }

    // ------------------------ auxiliares ------------------------

    /** Placa não informada/vazia: 400 genérico. Fora do padrão (7 alfanuméricos): 400 "Placa inválida...". */
    private String lerPlaca(JsonObject data) throws RespostaException {
        String placa = JsonUtil.texto(data, "licensePlate");
        if (placa == null || placa.trim().isEmpty()) throw Resp.camposInvalidos();
        if (!Validator.plate(placa)) throw new RespostaException(400, Resp.MSG_PLACA_INVALIDA);
        return placa;
    }

    /** Veículo inexistente e veículo alheio (quando pedido por user) geram o MESMO 404. */
    private Vehicle buscarVisivel(AuthContext ctx, String placa) throws RespostaException, SQLException {
        Vehicle v = vehicleDao.buscarPorPlaca(placa);
        if (v == null || (!ctx.isAdmin() && !ctx.getUsername().equals(v.getOwnerUsername()))) {
            throw new RespostaException(404, Resp.MSG_VEICULO_NAO_ENCONTRADO);
        }
        return v;
    }

    private LocalDateTime agora() {
        return LocalDateTime.now().withNano(0);
    }

    private static String letras(String nome) {
        int i = 0;
        while (i < nome.length() && !Character.isDigit(nome.charAt(i))) i++;
        return nome.substring(0, i);
    }

    /** Número que vem depois das letras; nomes sem número vêm antes dos numerados. */
    private static long numero(String nome) {
        int i = letras(nome).length();
        int j = i;
        while (j < nome.length() && Character.isDigit(nome.charAt(j))) j++;
        if (j == i) return -1;
        return Long.parseLong(nome.substring(i, j));
    }
}
