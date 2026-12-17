# Coin Toss Overlay

Mod **cliente** para Hypixel SkyBlock (Minecraft **26.2 / Fabric**) que sustituye el mensaje de chat del 50/50 del casco por una animación de moneda en pantalla.

- `WOMP WOMP! You just DELETED a ...` → moneda girando que aterriza en **X** roja.
- `JACKPOT! You just DOUBLED a ...` → moneda girando que aterriza en **$** verde.

Los mensajes se ocultan **solo en tu cliente** mientras gira la moneda. Cuando la moneda aterriza y muestra el resultado, el **mensaje original vuelve a aparecer en el chat**. El mod **no envía ningún paquete** ni automatiza nada, es puramente visual + sonido local.

Si Hypixel manda **varios resultados a la vez**, se ponen en fila y se animan **uno por uno** (los más caros primero). Cada uno vuelve al chat al aterrizar (ver [Precios](#precios)).

## Requisitos

- Minecraft **26.2**
- **Fabric Loader 0.20.1 o superior**
- **Fabric API 0.161.1+26.2** (o superior para 26.2)

## Instalación

1. Instala Fabric para 26.2 desde el launcher.
2. Copia `dist/cointoss-1.0.0.jar` y el jar de Fabric API a `%APPDATA%\.minecraft\mods`.
3. Inicia el juego con el perfil de Fabric 26.2.

## Qué hace exactamente

| Parte | Archivo | Descripción |
| --- | --- | --- |
| Entrada del mod | `src/main/java/com/cointoss/CoinTossClient.java` | Registra el filtro de chat y la capa del HUD. |
| Detección | `src/main/java/com/cointoss/ChatFilter.java` | Escucha los mensajes del servidor, detecta `WOMP WOMP!` / `JACKPOT!`, extrae el nombre del objeto, oculta el mensaje, agrupa las ráfagas y lo reinyecta al chat al aterrizar. |
| Precios | `src/main/java/com/cointoss/Prices.java` | Lee `config/cointoss/prices.txt` y ordena la ráfaga por valor. |
| Animación | `src/main/java/com/cointoss/CoinFlipOverlay.java` | Cola de resultados, moneda dibujada con rectángulos (sin texturas), giro con easing, rebote, glow y textos de resultado. |
| Dibujo | `src/main/java/com/cointoss/Paint.java` | Utilidades de color, elipses y texto con sombra. |
| Sonido | `src/main/java/com/cointoss/Sfx.java` | Ticks estilo slot machine + jingle de victoria/derrota con sonidos vanilla. |

### Cómo se dibuja la moneda

No usa texturas ni modelos: la moneda es una elipse rasterizada con `fill(...)` y el giro se simula aplastando el ancho con `|cos(θ)|`. Por eso no hay riesgo de que falte un asset y no hay que registrar render pipelines nuevos.

## Ajustes rápidos

En `CoinFlipOverlay.java`:

```java
private static final float SPIN_SECONDS  = 2.00f; // duración del giro
private static final float TOTAL_SECONDS = 5.40f; // duración total en pantalla
private static final float RADIUS        = 34.0f; // tamaño de la moneda
private static final float TURNS         = 6.0f;  // vueltas antes de aterrizar
```

En `Sfx.java` puedes cambiar los sonidos (por ejemplo `NOTE_BLOCK_PLING`, `PLAYER_LEVELUP`, `VILLAGER_NO`).

Si Hypixel cambia el texto de los mensajes, solo hay que tocar los marcadores en `ChatFilter.java`:

```java
private static final String LOSS_MARKER = "WOMP WOMP!";
private static final String WIN_MARKER  = "JACKPOT!";
```

## Probar sin Hypixel

En un mundo con trucos, los mensajes se pueden simular con comandos de sistema
(los mismos que usa Hypixel, no chat de jugador):

```
/tellraw @a {"text":"JACKPOT! You just DOUBLED a Necron's Handle"}
/tellraw @a {"text":"WOMP WOMP! You just DELETED a Necron's Handle"}
```

El mensaje debe desaparecer del chat, aparecer la moneda y, cuando aterrice, el mensaje vuelve al chat.

## Precios

Cuando Hypixel manda **varios resultados a la vez** (varios items en la misma
ráfaga), el mod oculta todos los mensajes, los pone en fila y muestra **una
moneda por cada uno**, uno detrás de otro. El orden de la fila es del más caro
al más barato.

Al aterrizar cada moneda, su mensaje original vuelve al chat (en el mismo
momento en que se ve el resultado).

El orden se define en `config/cointoss/prices.txt`, que se crea solo la primera
vez que abres el juego con el mod. Se puede editar **con el juego abierto**: se
recarga en el siguiente 50/50. El archivo incluido trae la lista aproximada
aportada por el usuario (366 entradas).

```
# Nombre del item = precio
Divan's Alloy = 1650000000
Necron's Handle = 429000000
Wither Shield = 187000000
```

- Solo importa el **orden**; los números pueden ser los que quieras.
- Si una línea **no** lleva `=`, se usa el orden del archivo (arriba = más caro).
- No distingue mayúsculas e ignora apóstrofes, guiones, estrellas y prefijos de
  reforge: `⚚ Heroic Necron's Handle ✪✪✪✪✪` también encuentra `Necron's Handle`.
- Los items que no están en la lista valen 0; si en la ráfaga hay varios
  desconocidos, se muestra el doblado antes que el borrado.
- Nombres con niveles aceptan número o romano (`Chimera 1` / `Chimera I`).
- `Hyperion` y `Terminator` no venían en la lista: agrégalos con un valor
  aproximado si los vas a usar.

Reglas de la ráfaga:

1. Se agrupan los mensajes que llegan en **350 ms**.
2. Se ordenan de **más caro a más barato** y se animan en fila.
3. Al aterrizar cada moneda, su mensaje original aparece en el chat.
4. Si hay más en cola, se muestra un contador `+N more` sobre la moneda.

## Compilar

Necesitas **JDK 25 o superior** (el build apunta a Java 25).

```bat
gradlew.bat build
```

El jar sale en `build/libs/cointoss-1.0.0.jar`.

Para una vista previa automática (lanza el cliente, entra a un mundo y simula
una ráfaga de 3 resultados cada 20 segundos, sin enviar nada al servidor):

```bat
gradlew.bat runClient -Pdemo -PquickWorld=nombreDelMundo
```

> Nota: el proyecto usa Loom `1.19-SNAPSHOT` + Gradle 9.8.2, que es la combinación del template oficial de Fabric para 26.2. La primera compilación descarga Minecraft y las mappings (puede tardar unos minutos).

## Aviso

Es un mod client-side de calidad de vida (igual que los filtros de chat de Skytils/NEU). No modifica el juego del servidor, no envía paquetes y no automatiza ninguna acción.
