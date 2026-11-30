package server;

import javax.swing.SwingUtilities;

public class ServerMain {

    /** Uso: java server.ServerMain [porta]  (a porta também pode ser digitada na tela). */
    public static void main(String[] args) {
        String porta = args.length > 0 ? args[0] : null;
        SwingUtilities.invokeLater(() -> new ServerFrame(porta).setVisible(true));
    }
}
