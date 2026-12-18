package lost.audio;

/**
 * Algo a lo que pedirle que suene un efecto. El mundo y los menús solo conocen
 * esto: no saben cómo se mezcla ni si hay tarjeta de sonido, y en las pruebas
 * se puede sustituir por uno que solo apunte lo que le piden.
 */
@FunctionalInterface
public interface SoundPlayer {

    void play(Sound sound);

    /** Corta ese efecto si está sonando: para los que acompañan a algo que se puede interrumpir (cargar, curarse). */
    default void stop(Sound sound) {
    }
}
