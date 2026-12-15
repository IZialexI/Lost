package juego.input;

import java.util.Set;

/**
 * Foto de lo que está haciendo un dispositivo ahora mismo: qué acciones
 * mantiene pulsadas y, si tiene stick, dónde está. La usa la pantalla de
 * prueba de entrada para dibujar cada dispositivo por separado.
 *
 * @param name     nombre para mostrar («Teclado», «Mando Xbox 1»...).
 * @param type     tipo, que decide los glifos.
 * @param held     acciones que se mantienen en este paso.
 * @param hasStick si el dispositivo tiene stick (el teclado no).
 * @param stickX   stick izquierdo en X, de -1 a 1.
 * @param stickY   stick izquierdo en Y, de -1 a 1 (positivo abajo).
 */
public record DeviceState(String name, DeviceType type, Set<Action> held, boolean hasStick, double stickX, double stickY) {
}
