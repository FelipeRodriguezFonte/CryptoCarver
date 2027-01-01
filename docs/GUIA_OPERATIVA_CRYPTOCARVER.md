# CryptoCarver — guía operativa

CryptoCarver es una aplicación de laboratorio para desarrollar, probar y diagnosticar operaciones criptográficas. No está diseñada para custodiar secretos de producción.

Los nombres de menús y botones son los de la interfaz en español. El idioma se cambia en
**Ver → Idioma**.

## Arranque

En macOS y Linux, desde la raíz del proyecto:

```bash
./run-modern.sh
```

También se puede ejecutar con Maven (`mvn javafx:run`) o empaquetar con `mvn package`. El JAR resultante es `target/cryptocarver-<version>.jar`, donde la versión procede del `pom.xml`.

Para una entrega verificable (JAR, SBOM CycloneDX, SHA-256 y manifiesto), ejecutar
`bash scripts/build-release.sh`. El checklist completo se encuentra en
[RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md).

Los paquetes nativos se crean con `./package_macos.sh`, `package_windows.bat` y
`bash package_linux.sh`; los tres usan `jpackage`, que incluye un runtime Java en
el paquete resultante.

## La ventana

- **Menú lateral.** Tiene las secciones y, dentro de cada una, sus operaciones. La búsqueda de
  arriba (`⌘K`, o `Ctrl+K`) encuentra una operación por su nombre, en español o en inglés. Sin
  escribir nada, empieza por las recientes y las favoritas.
- **Inicio.** Pegue un dato o suelte un archivo para saber qué es. Debajo están **Recientes**, con
  las cinco últimas operaciones ejecutadas, y **Favoritos**, con las marcadas con la estrella.
- **La página.** A la izquierda va lo que entra y a la derecha, el resultado. En una ventana
  estrecha el resultado pasa debajo.
- **La cabecera.** Muestra la ruta de la operación y sus acciones: **Cargar ejemplo** y
  **Limpiar**, cuando la página las tiene; la estrella de favoritas; la ayuda (`?`),
  **Guardar sesión**, **Shelf** e **Inspector**. Para volver también a las opciones iniciales, use
  **Operación → Restablecer valores predeterminados**.
- **Los valores largos.** Una clave que no cabe en su campo sigue en la línea de abajo, sin saltos en el
  dato. En los PEM la letra se reduce un poco, si hace falta, para que sus líneas salgan enteras.
- **Abrir un archivo.** Los campos que piden un certificado, una clave o un documento llevan
  **Abrir archivo…**; también puedes arrastrar el archivo hasta el campo. Uno binario (DER) entra
  escrito como lo lee la operación. En Validación AdES y en las listas de confianza el campo solo
  nombra el archivo y se usan sus bytes tal cual.
- **Deshacer.** **Limpiar** vacía solo la página abierta. Si al limpiar, al restablecer o al cargar un ejemplo se
  pierde algo que habías escrito, durante unos segundos puedes recuperarlo con **Deshacer** en el
  aviso, con **Editar → Deshacer** o con `⌘Z` (`Ctrl+Z` en Windows y Linux). Vuelven los datos; el
  resultado hay que calcularlo otra vez.
- **El resultado.** Cuando lo hay, aparecen sus botones: **Copiar**, **Usar en…**, para llevarlo a
  otra operación, **Añadir al Shelf**, para guardar la operación entera, **Ampliar** y **Guardar en sesión**,
  para que salga en lo que se exporta de ella. Algunas operaciones
  añaden **Explicar**. En los valores hexadecimales, **Con espacios** cambia cómo se ven. Se copian
  seguidos, salvo que marques **Operación → Copiar con los espacios que se ven**; al guardar o usar en otra
  página el dato va siempre seguido.
- **Los informes.** Cuando la operación devuelve varios datos, el principal va arriba, que es el
  que copia **Copiar**, y el resto en filas. Si se comprobaba algo, arriba se lee si es válido. **Ver como
  texto** muestra el informe sin dibujar.

- **La barra de menús.** **Ir** lleva a cualquier operación, por secciones. **Operación** reúne lo que se hace
  con la página abierta: ejecutar, cargar el ejemplo, limpiar, restablecer, copiar o guardar el resultado y marcarla como
  favorita. **Archivo** guarda, recupera y exporta la sesión, y **Laboratorio** tiene los ejercicios, las
  evidencias y los perfiles de prueba. Lo que no se puede usar en ese momento sale en gris.
- **Diseñador de procesos.** Para añadir un bloque, haga doble clic en la lista o arrástrelo al lienzo. Con el
  teclado, `↓` pasa del buscador a la lista, las flechas la recorren e Intro añade el bloque.

## Shelf

**Shelf**, en la cabecera (`⌘⇧V`, o `Ctrl+Mayús+V`), abre un panel al lado de la operación con lo guardado.

- **Guardar.** **Añadir al Shelf**, en el resultado, guarda también lo que lo acompaña: la clave, el IV, el
  texto cifrado y la etiqueta, cada uno con su nombre. No guarda contraseñas ni las opciones elegidas. Con
  la visibilidad enmascarada u oculta guarda solo el resultado, si se puede ver.
- **Usar.** Pulse el campo que quiere rellenar. Arriba sale lo que **encaja en ese campo**; pulse un valor y se
  escribe en él. Si el campo tiene formato, se elige solo.
- **Copiar** está en cada fila. El menú **⋯** lleva el valor a otra operación, lo renombra, lo fija o lo elimina.
  Lo eliminado se recupera con **Deshacer**.
- **Gestionar y comparar…** abre la página completa, con notas, etiquetas y comparación.

## Exportar la sesión

**Guardar en sesión**, en un resultado, lo añade al registro del Inspector. En **⋯** se le pone nombre o se quita.
**Archivo → Exportar sesión…**, o **Exportar** en el Inspector, escribe el registro entero en uno o varios de estos
formatos, todos con el mismo contenido:

| Formato | Para qué |
|---|---|
| Informe (HTML) | Leerlo o imprimirlo. Cada paso tiene su entrada y su resultado, con un botón para copiar cada valor. |
| Datos (JSON) | Programas. Los nombres no cambian con el idioma: `steps[1].outputs.output.value` es el resultado del segundo paso. |
| Hoja de cálculo (CSV) | Un dato en cada fila, con su paso, su formato y sus bytes. |

Con un formato se elige el nombre del archivo. Con varios se elige la carpeta, y se guardan juntos y con el mismo
nombre, sin sustituir lo que ya haya en ella.

Cuando un paso usa el resultado de otro anterior, se dice de cuál sale. Los hash que prueban que nada ha cambiado
van al final. **Incluir claves en claro** decide si salen las claves, los PIN y las contraseñas; sin ellas, el
archivo indica dónde había una. Con la visibilidad enmascarada u oculta no salen nunca, ni tampoco los valores
sensibles.

Lo que no se guardó en el registro está en el histórico: seleccione las operaciones en **Histórico → Operaciones
recientes** y pulse **Exportar… → Las seleccionadas…**. Sale lo mismo, sin los hash.

**Guardar sesión**, en la cabecera, es otra cosa: conserva los campos de la página y el registro para volver a
abrirlos en CryptoCarver.

## Formatos y conversor

Cada dato lleva su formato al lado: el de entrada, junto a la entrada, y el de salida, junto al
resultado. No hay un formato común a toda la aplicación ni conversiones implícitas.

En **Utilidades → Conversión manual** el resultado cambia mientras se escribe. **Convertir datos**
hace lo mismo y además lo guarda en el histórico. **Intercambiar** pasa el resultado a la entrada y
cambia los dos formatos de lado, para deshacer una conversión o comprobarla.

Los dos selectores tienen los mismos formatos: Texto (UTF-8), Hexadecimal, Base64, Base64URL, Base32,
Base94, URL, Binario, Decimal, BCD y COMP-3. Para empaquetar un número, elija **BCD** o **COMP-3** en la
entrada y **Hexadecimal** en la salida; para leerlo, al revés. Si los bytes no se pueden escribir en el
formato elegido, la página lo dice debajo de la entrada.

**Transformar los bytes**, debajo, invierte el orden de los bytes por palabra, comprime y descomprime,
desplaza bits (la entrada, siempre en hexadecimal) y extrae el hexadecimal de una traza.

### EBCDIC

Para datos procedentes de mainframe, marque **Activar conversión EBCDIC** en esa misma página y elija el sentido y la página de códigos:

- **Decodificar EBCDIC → UTF-8** interpreta los bytes de entrada con la página de códigos elegida y muestra los bytes UTF-8 en el formato del resultado.
- **Codificar UTF-8 → EBCDIC** acepta texto UTF-8, o sus bytes en otro de los formatos de entrada, y muestra los bytes EBCDIC en el formato del resultado.

Por ejemplo, con entrada hexadecimal `48656C6C6F` (`Hello` en UTF-8) e `IBM037 — US/Canada`, al codificar sale `C885939396`. Codificar rechaza las secuencias UTF-8 mal formadas y no permite un resultado de tipo texto, porque los bytes EBCDIC no son texto UTF-8.

La conversión EBCDIC no se activa sola aunque los bytes lo parezcan. Así no se transforman por accidente datos UTF-8, binarios o cifrados. La aplicación recuerda el último sentido y la última página de códigos.

### Base64URL

En la misma página, elija **Base64URL** como formato de entrada o de salida. Usa RFC 4648 sin padding (`=`), el formato esperado por JOSE/JWT/JWE. La decodificación acepta tanto valores con padding como sin él. Si el resultado se muestra como texto y hay bytes que no son UTF-8, se ven como `�` y la página lo avisa; elija **Hexadecimal** o **Base64** para no perderlos.

## XAdES y TSA

En **Seguridad XML → Firmar XML (XAdES)**:

1. Elija el archivo XML.
2. Elija el origen de la firma. Con **Keystore local / PEM**, indique el archivo y su contraseña y pulse **Cargar claves**. **Token PKCS#11 conectado** usa la sesión abierta en la página del token.
3. Seleccione el alias de la clave, el nivel de firma y el empaquetado.
4. Para los niveles T, LT y LTA, elija una TSA de la lista o escriba una URL `http(s)`. **Probar TSA** comprueba que responde.
5. Pulse **Firmar XML**.

Las TSA de la lista son DigiCert y FreeTSA. Si la suya pide usuario o token, indíquelo en **Autenticación TSA**: no se guarda, tampoco en los perfiles de TSA, que solo tienen nombre y URL.

En **Seguridad XML → Verificar XML (XAdES)** pegue el XML firmado y pulse **Verificar XML**. Para comprobar también la confianza de la cadena, indique un truststore PKCS#12 o JKS. **Guardar informes…** deja los informes de la validación en la carpeta que elija. **Sello de tiempo RFC 3161**, en la misma sección, pide y valida sellos sueltos.

## Temas

**Ver → Apariencia** cambia los colores de todas las ventanas al momento, y se recuerda. **Sistema** sigue al
sistema operativo. Los claros son **Claro**, **Papel**, **Cielo**, **Amanecer**, **Latte** y **Berenjena**. Los
oscuros, **Oscuro**, **Medianoche**, **Violeta**, **Dracula**, **Nord**, **Tokyo Night**, **Gruvbox**, **Neón**,
**Terminal** y **Alto contraste**, que marca todos los bordes. De Amanecer a Berenjena y de Dracula a Neón, la barra
lateral va en color.

## Histórico, sesiones y secretos

**Histórico → Operaciones recientes** lista lo ejecutado. Al elegir una operación se ven sus detalles, y con dos elegidas, **Comparar 2** las pone una al lado de otra. **Exportar…** guarda las seleccionadas, o todas las que se ven, como informe, JSON o CSV; también las copia como Markdown o las convierte en receta. **Añadir al Shelf** guarda la operación entera, con su clave y su IV. **Importar receta** y **Limpiar histórico** están encima de la lista.

Los valores sensibles se muestran y se exportan según la visibilidad elegida en **Valores**, en esa página, o en el menú **Seguridad**. La barra inferior dice siempre cuál está activa:

- **Laboratorio inseguro** (`FULL_LAB`; la barra inferior dice «Todo a la vista») muestra todos los valores. Es la opción inicial.
- **Enmascarado** (`MASKED`; «Enmascarada») sustituye los valores secretos y los sensibles por `***MASKED***`.
- **Oculto** (`REDACTED`; «Oculta») marca además los secretos como `***REDACTED***`, y en las recetas exportadas ni siquiera aparecen.

Los datos se guardan en `~/.cryptocarver`: histórico, sesiones guardadas, plantillas, ajustes y la lista del Laboratorio de claves, esta última sin el material de las claves. Si falta el histórico o faltan las sesiones y existe la carpeta antigua `~/.crypto-calculator`, se copian de ella. Con `-Dcryptocarver.profile=nombre` se usa `~/.cryptocarver-nombre`, para probar otra versión sin tocar los datos de la instalada.

El histórico puede contener claves, también las post-cuánticas, para repetir y estudiar pruebas. No copie esos archivos a entornos de producción ni los trate como almacenamiento seguro.

## PKCS#11 y SoftHSM

**SoftHSM** es una implementación de token PKCS#11 por software. Sirve para practicar la integración con un HSM sin disponer de un dispositivo físico; sus claves viven en un almacén local protegido por un PIN, no en un módulo hardware certificado. La [prueba rápida con SoftHSM](PKCS11_SOFTHSM_QUICKSTART.md) crea uno desde cero.

Abra **Claves → Herramientas → Token PKCS#11**, complete la ruta de la biblioteca nativa (`.dylib`, `.so` o `.dll`), el índice del slot y el PIN de usuario, y pulse **Conectar e inspeccionar**. El PIN se entrega al proveedor `SunPKCS11` para abrir la sesión, se borra del campo inmediatamente y no se guarda en perfiles, ajustes ni histórico. **Guardar perfil** conserva el resto de los datos de conexión.

Tras conectar, CryptoCarver muestra únicamente metadatos de objetos. Las claves privadas y secretas siguen siendo manejadores opacos dentro del token. En **Qué hacer con el token** hay una pestaña para cada tarea:

- **Firmar**: firma y verifica datos hexadecimales con la clave privada elegida.
- **JWT**: crea un JWS/JWT compacto a partir de los claims en JSON.
- **CMS**: crea un CMS/PKCS#7 SignedData en Base64 con la clave y su certificado X.509, con el contenido incluido o separado.
- **Certificados**: muestra o actualiza la cadena PEM de un certificado.
- **Envolver claves**: envuelve y desenvuelve claves dentro del token, si la clave lo permite.

Con el token conectado, sus claves también sirven en otras páginas: una clave secreta, en **Firmas y MAC → Códigos de autenticación (MAC)**, eligiendo **Token PKCS#11** como origen de la clave; una clave privada, al firmar XML, PDF (PAdES), contenedores ASiC y CMS. **Cifrados simétricos** no admite claves del token: solo claves escritas o del Laboratorio de claves.

Ninguna de estas operaciones convierte la clave privada en PEM ni la escribe en el histórico.

La compatibilidad concreta depende del módulo PKCS#11. Los algoritmos o rellenos que el token no ofrece fallan de forma explícita; nunca se sustituye la operación por una clave exportada.

## Diagnóstico y logs

Abra **Ayuda → Diagnóstico** para obtener un informe copiable de la versión, el sistema y las bibliotecas. El informe omite deliberadamente claves, contraseñas, entradas y rutas de usuario.

Los componentes que utilizan SLF4J registran advertencias y errores mediante `src/main/resources/simplelogger.properties`. El nivel por defecto es `warn`; para una sesión de depuración, edite temporalmente `org.slf4j.simpleLogger.defaultLogLevel=info` y vuelva a compilar.

## Verificación antes de compartir un resultado

- Confirme algoritmo, parámetros, tamaños y formatos en el **Inspector**, que se abre desde la cabecera.
- Revise los detalles de la operación en el histórico.
- Compruebe en la barra inferior la visibilidad de los secretos antes de exportar o hacer una captura.
- Para XAdES, distinga entre integridad válida y confianza de cadena válida.
- Para PQC, pruebe generación, firma/verificación o encapsulación/decapsulación en la misma familia de parámetros.

## Procesos desde la línea de comandos

Ejecute un proceso guardado del **Diseñador de procesos** con:

```bash
java -jar target/cryptocarver-<version>.jar --cli run-process docs/examples/processes/visa-hce.json \
  --set luk.smUdk=94E3194C02105E3B153438D562D5A49D \
  --set msd.atc=0001
```

La forma general es `run-process <archivo.json> [--set nodo.param=valor ...] [--json] [--reveal-secrets]`.
El comando muestra `nodo.output` para cada nodo; las salidas clasificadas como secretas se muestran como `••••` con su longitud. `--reveal-secrets` muestra los valores completos. Los secretos no se guardan en el JSON y deben proporcionarse al ejecutar; evite dejar claves reales en el historial de la terminal. El comando rechaza nodos de escritura de archivos.

Para ejecutar el mismo proceso con varias entradas, use `--batch` con un CSV o JSONL. Cada columna debe llamarse `nodo.parametro` y sustituye ese parámetro en su fila, igual que `--set`. Los `--set` adicionales se aplican a todas las filas. Una columna desconocida invalida la cabecera antes de ejecutar. Los errores de una fila se registran y el resto continúa; la salida incluye el número de fila, las salidas `nodo.output` y un campo de error. El código de salida es 3 si alguna fila falla, o 0 si todas terminan bien. La política de secretos y el rechazo de nodos de escritura de archivos son los mismos que en el modo individual.

```bash
java -jar target/cryptocarver-<version>.jar --cli run-process docs/examples/processes/visa-hce.json \
  --batch docs/examples/processes/visa-hce.csv --format csv --output jsonl
```

La forma general es `run-process <archivo.json> --batch <archivo|-> [--format csv|jsonl] [--output csv|jsonl] [--set nodo.param=valor ...] [--reveal-secrets]`. El guion `-` lee de la entrada estándar. `--reveal-secrets` también muestra valores secretos en la salida del lote; úselo solo cuando proceda.

### Lotes TR-31

La KBPK se obtiene exclusivamente de una variable de entorno. Las filas CSV/JSONL no incluyen la KBPK. Para `unwrap`, cada fila requiere `block`; para `wrap`, use `material`, `usage`, `version`, `algorithm`, `mode` y `exportability`. `optionalBlocks` acepta la codificación compacta `NNRR...` opcional. Por defecto las claves en claro se redactan en entradas y salidas; `--reveal-secrets` las muestra completas.

```bash
export TR31_KBPK='<KBPK hexadecimal>'
java -jar target/cryptocarver-<version>.jar --cli tr31-batch unwrap entrada.jsonl \
  --kbpk-env TR31_KBPK --format jsonl --output csv
java -jar target/cryptocarver-<version>.jar --cli tr31-batch wrap claves.csv \
  --kbpk-env TR31_KBPK --format csv --output jsonl
cat bloques.jsonl | java -jar target/cryptocarver-<version>.jar --cli tr31-batch unwrap - --kbpk-env TR31_KBPK
```

Cada fila fallida conserva su error y las demás continúan; el código de salida es 3 si hubo algún error. `--reveal-secrets` desactiva la redacción de claves en claro. La operación de solo lectura «TR-31 → Header JSON» está disponible en el catálogo batch y en la API local; las operaciones con KBPK quedan fuera de la API.

Hay tres procesos de ejemplo en `docs/examples/processes/`, verificados con vectores conocidos:

- `mc-data-storage.json`: `MC_DS_PARTIAL_KEY`, `MC_DS_DIGEST` y `MC_DS_SUMMARY`; requiere `--set summary.un=11223344`.
- `visa-hce.json`: `VISA_HCE_LUK`, `VISA_HCE_MSD` y `VISA_HCE_QVSDC`; requiere `--set luk.smUdk=94E3194C02105E3B153438D562D5A49D --set msd.atc=0001`.
- `emv-secure-messaging.json`: `EMV_SM_CARD_KEY`, `EMV_SM_SESSION_KEY` y `EMV_SM_MAC`; requiere `--set card.smMk=862F13DF807A13B9D9AEAEC885FE7CA4 --set session.smAc=51DB71A5DCC47F8A --set mac.smAc=51DB71A5DCC47F8A --set mac.atc=0010`.

## API REST local

El servidor local solo enlaza `127.0.0.1`. Inícielo desde la CLI con `serve [--port 8787]`; `GET /health` comprueba disponibilidad y `GET /openapi.json` publica la especificación actualizada desde el catálogo batch.

`GET /v1/operations` devuelve un objeto indexado por slug estable, con descripción. Para transformar texto envíe JSON con el campo `input` a `POST /v1/transform/{operation}`. La respuesta contiene el slug y `result`; si la operación devuelve JSON, `result` contiene ese JSON serializado como texto.

```bash
curl http://127.0.0.1:8787/v1/operations
curl -X POST http://127.0.0.1:8787/v1/transform/sha-256 \
  -H 'Content-Type: application/json' -d '{"input":"abc"}'
```

El slug se obtiene de los nombres del catálogo: por ejemplo, `SHA-256 (UTF-8 → Hex)` es `sha-256`, `SHA3-256 (UTF-8 → Hex)` es `sha3-256`, CRC32C es `crc32c` y `UTF-8 → Hexadecimal` es `utf8-to-hex`. Los endpoints anteriores `/v1/sha256`, `/v1/base64url/encode` y `/v1/base64url/decode` siguen disponibles. El límite de petición es 1 MiB, y cada ruta admite unas 20 peticiones por segundo: si se supera, responde 429. Una operación desconocida responde 404; JSON o entradas no válidas responden 400 con un mensaje claro. El servicio no ofrece operaciones con claves ni PIN.

El catálogo incluye SHA-1, SHA-224, SHA-512/256, SHA3-256, SHA3-384, SHA3-512, SHAKE128 (32 bytes), SHAKE256 (64 bytes), BLAKE2b-256/512, BLAKE2s-256 y MD5 (marcado como legacy), CRC32/CRC32C, conversiones Base32/Base58/Base94 y BCD empaquetado, AMEX SE, validación PAN, Track 2, EMV TLV, estado APDU e inspección ASN.1/TLV, además de las transformaciones previas. BCD rellena con un cero inicial las entradas decimales de longitud impar.

## Informe de cadena PKI por línea de comandos

`chain-report <cadena.pem>` escribe un diagnóstico Markdown en la salida estándar. Opcionalmente, `--truststore archivo.p12 --password-env VAR` carga un truststore PKCS#12; el secreto se lee solo de la variable de entorno indicada. Se pueden añadir CRL u OCSP locales con `--crl archivo.crl` y `--ocsp archivo.der` (repetibles). El informe no realiza consultas de red por defecto.
