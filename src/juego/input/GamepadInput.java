package juego.input;

/**
 * La entrada de un jugador ligada a un mando concreto: el segundo jugador
 * drop-in usa la suya propia, separada de la del primero.
 * <p>
 * El mando puede desconectarse a mitad de partida; entonces deja de responder
 * (todo a 0) en vez de reventar.
 */
final class GamepadInput implements PlayerInput {

    /** El mando de este jugador, o {@code null} si se desconectó. */
    private Gamepad gamepad;

    GamepadInput(Gamepad gamepad) {
        this.gamepad = gamepad;
    }

    /** Se llama cuando el mando ligado se desconecta. */
    void onDisconnected() {
        gamepad = null;
    }

    @Override
    public boolean isDown(Action action) {
        return gamepad != null && gamepad.isDown(action.getButton());
    }

    @Override
    public boolean wasPressed(Action action) {
        return gamepad != null && gamepad.wasPressed(action.getButton());
    }

    @Override
    public double stickX() {
        return gamepad == null ? 0 : gamepad.getStickX();
    }

    @Override
    public double stickY() {
        return gamepad == null ? 0 : gamepad.getStickY();
    }
}