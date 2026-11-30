package server.service;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import server.database.SpotDao;
import server.database.SqlUtil;
import server.model.ParkingSpot;

import java.sql.SQLException;

/**
 * Vagas (somente admin altera). A ocupação/liberação NÃO é feita aqui:
 * é consequência de entervehicle / exitvehicle (ParkingService).
 */
public class SpotService {

    private static final String MSG_VAGA_NAO_ENCONTRADA = "Vaga não encontrada. Verifique o nome informado.";
    private static final String MSG_NOME_DUPLICADO = "Já existe uma vaga com esse nome.";
    private static final String MSG_VAGA_OCUPADA = "A vaga está ocupada. Registre a saída do veículo antes de alterá-la.";
    private static final String MSG_OCUPAR_MANUAL =
            "Não é possível marcar a vaga como ocupada manualmente. A ocupação é feita pela entrada do veículo.";
    private static final String MSG_NENHUMA_ALTERACAO = "Nenhuma alteração informada para a vaga.";

    private final AuthService auth;
    private final SpotDao spotDao = new SpotDao();

    public SpotService(AuthService auth) {
        this.auth = auth;
    }

    /** createvaga (admin). O status inicial "disponivel" é atribuído pelo servidor. */
    public JsonObject criar(JsonObject data) throws RespostaException, SQLException {
        AuthContext ctx = auth.autenticar(data);
        auth.exigirAdmin(ctx, Resp.MSG_SO_ADMIN);

        String nome = JsonUtil.texto(data, "spotName");
        Integer andar = JsonUtil.inteiro(data, "floor");
        String tipo = JsonUtil.texto(data, "type");
        if (!Validator.spotName(nome) || andar == null || !Validator.type(tipo)) {
            throw Resp.camposInvalidos();
        }
        if (spotDao.existeNome(nome)) {
            throw new RespostaException(409, MSG_NOME_DUPLICADO);
        }
        try {
            spotDao.inserir(nome, andar, tipo);
        } catch (SQLException e) {
            if (SqlUtil.ehViolacaoDeIntegridade(e)) throw new RespostaException(409, MSG_NOME_DUPLICADO);
            throw e;
        }
        return Resp.criar(201, "Vaga criada com sucesso", null);
    }

    /** getvagas (user e admin): todas as vagas. */
    public JsonObject listar(JsonObject data) throws RespostaException, SQLException {
        auth.autenticar(data);

        JsonArray lista = new JsonArray();
        for (ParkingSpot v : spotDao.listar()) {
            JsonObject o = new JsonObject();
            o.addProperty("floor", v.getFloor());
            o.addProperty("spotName", v.getSpotName());
            o.addProperty("status", v.getStatus());
            o.addProperty("licensePlate", v.getLicensePlate()); // null quando livre
            o.addProperty("type", v.getType());
            lista.add(o);
        }
        return Resp.criar(200, "Vagas obtidas com sucesso", lista);
    }

    /** deletevaga (admin). Vaga ocupada não pode ser excluída. */
    public JsonObject remover(JsonObject data) throws RespostaException, SQLException {
        AuthContext ctx = auth.autenticar(data);
        auth.exigirAdmin(ctx, Resp.MSG_SO_ADMIN);

        String nome = JsonUtil.texto(data, "spotName");
        if (!Validator.spotName(nome)) throw Resp.camposInvalidos();

        ParkingSpot vaga = spotDao.buscarPorNome(nome);
        if (vaga == null) throw new RespostaException(404, MSG_VAGA_NAO_ENCONTRADA);
        if (ParkingSpot.OCUPADA.equals(vaga.getStatus())) {
            throw new RespostaException(409, "A vaga está ocupada. Registre a saída do veículo antes de excluí-la.");
        }
        if (!spotDao.remover(vaga.getSpotName())) throw new RespostaException(404, MSG_VAGA_NAO_ENCONTRADA);
        return Resp.criar(200, "Vaga removida com sucesso", null);
    }

    /**
     * updatevaga (somente admin): newSpotName, floor e/ou status.
     *  - status aceito: "disponivel" ou "fora_de_servico" ("ocupada" só pela entrada de um veículo);
     *  - vaga ocupada não pode ser alterada (registre a saída antes);
     *  - campos omitidos preservam o valor atual.
     */
    public JsonObject atualizar(JsonObject data) throws RespostaException, SQLException {
        AuthContext ctx = auth.autenticar(data);
        auth.exigirAdmin(ctx, Resp.MSG_SO_ADMIN);

        String nome = JsonUtil.texto(data, "spotName");
        if (!Validator.spotName(nome)) throw Resp.camposInvalidos();

        boolean temNovoNome = data.has("newSpotName");
        boolean temAndar = data.has("floor");
        boolean temStatus = data.has("status");
        if (!temNovoNome && !temAndar && !temStatus) {
            throw new RespostaException(400, MSG_NENHUMA_ALTERACAO);
        }

        String novoNome = temNovoNome ? JsonUtil.texto(data, "newSpotName") : null;
        Integer novoAndar = temAndar ? JsonUtil.inteiro(data, "floor") : null;
        String status = temStatus ? JsonUtil.texto(data, "status") : null;

        if ((temNovoNome && !Validator.spotName(novoNome))
                || (temAndar && novoAndar == null)
                || (temStatus && !Validator.spotStatus(status))) {
            throw Resp.camposInvalidos();
        }
        if (temStatus && ParkingSpot.OCUPADA.equals(status)) {
            throw new RespostaException(400, MSG_OCUPAR_MANUAL);
        }

        ParkingSpot atual = spotDao.buscarPorNome(nome);
        if (atual == null) throw new RespostaException(404, MSG_VAGA_NAO_ENCONTRADA);
        if (ParkingSpot.OCUPADA.equals(atual.getStatus())) throw new RespostaException(409, MSG_VAGA_OCUPADA);

        if (temNovoNome && !novoNome.equalsIgnoreCase(atual.getSpotName()) && spotDao.existeNome(novoNome)) {
            throw new RespostaException(409, MSG_NOME_DUPLICADO);
        }

        String nomeFinal = temNovoNome ? novoNome : atual.getSpotName();
        int andarFinal = temAndar ? novoAndar : atual.getFloor();
        String statusFinal = temStatus ? status : atual.getStatus();

        try {
            // vaga não ocupada => não há placa vinculada
            if (!spotDao.atualizar(atual.getSpotName(), nomeFinal, andarFinal, statusFinal, null)) {
                throw new RespostaException(404, MSG_VAGA_NAO_ENCONTRADA);
            }
        } catch (SQLException e) {
            if (SqlUtil.ehViolacaoDeIntegridade(e)) throw new RespostaException(409, MSG_NOME_DUPLICADO);
            throw e;
        }
        return Resp.criar(200, "Vaga atualizada com sucesso", null);
    }
}
