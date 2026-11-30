package client.view;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** O servidor envia horários em ISO 8601 (yyyy-MM-ddTHH:mm:ss); a separação em data e hora é feita aqui. */
final class Datas {
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private Datas() {}

    static String data(String iso) {
        LocalDateTime t = ler(iso);
        return t == null ? (iso == null ? "-" : iso) : t.format(DATA);
    }

    static String hora(String iso) {
        LocalDateTime t = ler(iso);
        return t == null ? "-" : t.format(HORA);
    }

    private static LocalDateTime ler(String iso) {
        if (iso == null) return null;
        try {
            return LocalDateTime.parse(iso.trim());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
