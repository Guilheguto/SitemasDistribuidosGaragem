package server.service;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

/** Monta respostas no formato padrão: { statusCode, message, data }. */
public final class Resp {

    public static final String MSG_SESSAO_EXPIRADA = "Sessão inválida ou expirada. Faça login novamente.";
    public static final String MSG_CAMPOS_INVALIDOS = "Campos obrigatórios ausentes ou inválidos.";
    public static final String MSG_TOKEN_AUSENTE = MSG_CAMPOS_INVALIDOS;
    public static final String MSG_ERRO_INTERNO = "Erro interno do servidor. Tente novamente mais tarde.";

    // permissões (cada método do protocolo tem o seu texto)
    public static final String MSG_SO_ADMIN = "Operação permitida somente a administradores";
    public static final String MSG_SO_ADMIN_READUSERS = "Operação permitida apenas para administradores.";
    public static final String MSG_SO_ADMIN_READVEHICLES = "Operação permitida somente a administradores.";
    public static final String MSG_SO_USUARIOS = "Operação permitida apenas para usuários.";

    public static final String MSG_PLACA_INVALIDA = "Placa inválida. Verifique a placa informada.";
    public static final String MSG_VEICULO_NAO_ENCONTRADO = "Veículo não encontrado. Verifique a placa informada.";
    public static final String MSG_NAO_ESTACIONADO = "O veículo não está estacionado.";

    private Resp() {}

    public static JsonObject criar(int statusCode, String message, JsonElement data) {
        JsonObject resp = new JsonObject();
        resp.addProperty("statusCode", statusCode);
        resp.addProperty("message", message);
        resp.add("data", data == null ? JsonNull.INSTANCE : data);
        return resp;
    }

    public static RespostaException camposInvalidos() {
        return new RespostaException(400, MSG_CAMPOS_INVALIDOS);
    }
}
