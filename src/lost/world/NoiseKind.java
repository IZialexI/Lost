package lost.world;

/**
 * Qué clase de ruido es, para saber cómo reaccionan los enemigos (ver {@link World#noise}).
 * <ul>
 *   <li>{@code STEP}: los pasos de Eclipse (andar, correr, caer, deslizarse). Quien lo oye se gira hacia allí y empieza a
 *       darse cuenta, como si la viera.</li>
 *   <li>{@code DISTRACTION}: algo que se va a mirar (una explosión del dron). Quien lo oye va andando hasta allí.</li>
 * </ul>
 */
enum NoiseKind { STEP, DISTRACTION }
