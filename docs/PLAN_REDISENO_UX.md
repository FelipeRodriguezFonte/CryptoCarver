# Rediseño de la interfaz

Rama `feat/ux-redesign`. `main` no se toca hasta que el propietario lo apruebe.

Recorrido objetivo: **pegar → reconocer → operar → entender**. El motor criptográfico no cambia.

## Cómo se prueba

`PACKAGE_PROFILE=ux ./package_macos.sh` crea «CryptoCarver ux»: otra aplicación, con sus datos en
`~/.cryptocarver-ux`. Convive con la instalada y no lee ni escribe sus claves, historial ni ajustes.

## Fases

| Fase | Contenido | Estado |
|---|---|---|
| 1. Piloto en Genérico | Una operación por página, hash y conversiones en vivo, Inspector legible | Hecha |
| 2. Resto de módulos | Páginas en Claves, Pagos, EMV, Certificados, Cifrado, Autenticación, PQC, XML, WSS, JOSE, COSE y Wallet; pestañas para las tareas que el árbol no lista | Hecha |
| 3. Campo de bytes único | Formato detectado, contador de bytes y error junto al campo en todas las entradas | Hecha |
| 4. Pegar y reconocer | Inicio con una caja que identifica JWT, PEM, TR-31, TLV, hexadecimal… y propone operaciones; arrastrar archivos | Hecha |
| 5. Encadenar y explicar | «Usar en…» en cada resultado y explicación paso a paso con los datos del usuario | Hecha |
| 6. Sistema visual | 4 tamaños de letra, 3 tipos de botón, una acción principal por página, selector de formato solo donde se aplica | Hecha |
| 7. Teclado y presentación | ⌘↩ ejecuta, ⌘⌥← y ⌘⌥→ (o ⌘[ y ⌘]) navegan, modo presentación | Hecha |

## Reglas

- Los favoritos, las configuraciones guardadas y las rutas de navegación siguen funcionando.
- Lo calculado en vivo no entra en el historial: solo entra al pulsar el botón de la operación.
- Cada fase termina con la batería completa en verde y una aplicación de prueba.

## Teclado y presentación

- Los atajos salen de `KeyboardShortcutRegistry`; menú, paleta, ayuda y modo presentación leen de ahí.
- El menú enseña las flechas porque el teclado español no tiene tecla propia para los corchetes.
- El modo presentación dibuja la ventana como si midiera 1100 puntos de ancho. No cambia los datos,
  la visibilidad de secretos ni el tamaño de la ventana, y no se recuerda al cerrar.
- `KeyboardAndPresentationUITest` y `NavigationTrailTest` lo comprueban.

## Reglas del sistema visual

- Botones: `primary-button` (uno visible por página), `secondary-button`, `quiet-button` y
  `danger-button` para borrar. Modificadores: `compact-button`, `on-chrome`.
- Letra: 12 (ayuda), 13 (base), 15 (sección) y 18 (título).
- Una página con sus propias acciones de resultado las lleva en un contenedor `result-actions`;
  la barra inferior oculta entonces las suyas.
- `ButtonAndTypeScaleTest` y `VisualSystemUITest` comprueban estas reglas; `ModulePagesUITest`
  recorre el árbol y las pestañas, y falla si algún panel queda sin acceso.
