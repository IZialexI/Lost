# Sonidos

Todas las grabaciones de partida son **CC0** (dominio público). Salvo el disparo, vienen de OpenGameArt;
licencia comprobada en la página de cada una el 16/12/2026. Aquí van ya recortadas y mezcladas: mono, 16 bits, 44,1 kHz.

| Fichero | De qué está hecho |
|---|---|
| `golpe1-3` | Filo (*20 Sword Sound Effects*), carne (*8 wet squish, slurp impacts*) y peso (*37 hits/punches*) |
| `muerte1-3` | Como el golpe, con dos capas de carne, cola más larga y un golpe grave sintetizado |
| `parry1-3` | Choque (*20 Sword Sound Effects*) con un golpe grave debajo (*37 hits/punches*) |
| `dash1-3` | Silbido (*Swish - bamboo stick weapon swhoshes*) y aire sintetizado |
| `disparo1-3` | Disparo real tal cual (ver «Disparo»); una sola toma, así que los tres son iguales y varía solo el tono del mezclador |
| `aire1-3` | El pico de un silbido de espada (*20 Sword Sound Effects*), acelerado y sin graves, con un brillo de hoja sintetizado |
| `onda`, `carga`, `cura`, `gancho`, `ascensor`, `alerta` | Sintetizados para el juego (18/12/2026), sin grabaciones de nadie |
| `explosion` | Sintetizado (19/12/2026, `.sim/sonido/dron.py`): chasquido, bola de fuego y bombo grave; sin grabaciones de nadie |
| `lento`, `normal` | Sintetizados: un tono y aire que caen (el tiempo se frena) o suben (vuelve) |

Páginas en `https://opengameart.org/content/`: `20-sword-sound-effects-attacks-and-clashes`,
`8-wet-squish-slurp-impacts`, `37-hitspunches`, `swish-bamboo-stick-weapon-swhoshes`.

## Disparo

- **Fuente**: BigSoundBank, sonido nº 438, «Shot in .357 Magnum 9mm».
- **Autor**: Joseph SARDIN. **Licencia**: CC0 (dominio público), indicada en la página el 18/12/2026.
- **URL**: https://bigsoundbank.com/shot-in-357-magnum-9-mm-s0438.html (descargado el OGG).
- **Cambios**: solo recorte del silencio y de la cola (1,1 s con fundido), pico a −1 dBFS y WAV mono 16 bits 44,1 kHz.

Desde el 17/12/2026 ya no se usa *Gunshot Sounds* (`gunshot-sounds`): la descarga trae un
`creativecommons.txt` que dice CC-BY 3.0 (Vincent Sevedge), no CC0. Si se vuelve a usar, hay que
comprobar la licencia y acreditarlo.
