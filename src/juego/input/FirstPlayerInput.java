package juego.input;

/**
 * La entrada del jugador 1 cuando hay coop: teclado y cualquier mando menos
 * el del jugador 2. Jugando solo se usa {@link Input}, que los junta todos;
 * en coop eso haría que el mando 2 moviera a los dos personajes a la vez.
 */
final class FirstPlayerInput implements PlayerInput {

    private final Keyboard keyboard;
    private final Gamepads gamepads;
    private final Gamepad secondPlayerPad;

    FirstPlayerInput(Keyboard keyboard, Gamepads gamepads, Gamepad secondPlayerPad) {
        this.keyboard = keyboard;
        this.gamepads = gamepads;
        this.secondPlayerPad = secondPlayerPad;
    }

    @Override
    public boolean isDown(Action action) {
        return keyboard.isDown(action.getKey()) || gamepads.isDown(action.getButton(), secondPlayerPad);
    }

    @Override
    public boolean wasPressed(Action action) {
        return keyboard.wasPressed(action.getKey()) || gamepads.wasPressed(action.getButton(), secondPlayerPad);
    }

    @Override
    public double stickX() {
        return gamepads.stickX(secondPlayerPad);
    }

    @Override
    public double stickY() {
        return gamepads.stickY(secondPlayerPad);
    }
}
