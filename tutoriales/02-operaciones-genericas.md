# Tutorial: Utilidades, Formatos y Flujos Reproducibles

![Sección Utilidades de CryptoCarver](imagenes/cryptocarver-02-genericas.jpeg)

Las utilidades son el banco de trabajo de CryptoCarver: preparan bytes, validan representaciones, conservan evidencias y permiten inspeccionar artefactos antes de llevarlos a una operación criptográfica. Este tutorial está organizado por intención: qué quieres hacer, con qué entrada verificable y qué resultado debe aparecer.

> Trabaja con datos de laboratorio. El histórico y Clipboard Shelf pueden conservar valores. No pegues claves privadas, PIN, credenciales ni información de producción.

## Mapa de decisión: Qué quiero hacer

| Quiero conseguir esto | Herramienta | Comprobación final |
|---|---|---|
| Calcular una huella reproducible | Hash y CRC32 | Algoritmo, bytes y digest completos |
| Cambiar de representación | Conversión manual | Round-trip y longitud de bytes |
| Intercalar un hexadecimal de dos filas | Hex comprimido | Filas y valor intercalado |
| Procesar varias entradas | Ejecución por lotes | Recuento y error por fila |
| Diseñar un flujo seguro | Diseñador de procesos | Simulación y contrato de cada nodo |
| Tratar un archivo sin cargarlo entero | Conversión de archivos | Tamaño y hash streaming |
| Crear un identificador público | Generador de UUID | UUID v4 con formato correcto |
| Obtener bytes de entropía | Generador aleatorio | Longitud solicitada y finalidad |
| Detectar errores de captura | Dígitos de control | Dígito y número completo |
| Verificar un cálculo de protocolo | Aritmética modular | Operación, operandos y módulo |
| Reutilizar evidencia de sesión | Clipboard Shelf | Clasificación, origen y formato |
| Entender un PEM, DER o JWK | Formatos clave y certificado | Tipo, algoritmo y fingerprint |
| Leer metadatos de un contenedor | Inspector de Crypto Envelope | Algoritmo, receptor, KCV y tamaño |
| Convertir un timestamp Unix a fecha legible | Conversor de Epoch | Instante UTC en formato ISO-8601 |
| Formatear o validar la sintaxis de un JSON | Formateador JSON | JSON indentado o mensaje de error de parseo |

## Antes de ejecutar: formato y bytes

El **Formato del payload**, junto a los datos, se aplica al contenido ordinario; una clave, IV, nonce, firma o certificado puede tener su propio formato. Un resultado inesperado casi siempre implica una diferencia de bytes: espacio final, salto de línea, `0x`, hexadecimal impar, UTF-8 frente a otra codificación o Base64URL frente a Base64.

| Representación | La persona escribe | La operación recibe |
|---|---|---|
| Texto (UTF-8) | Caracteres | Bytes UTF-8 |
| Hexadecimal | Dos caracteres por byte | Los bytes indicados |
| Base64 | Texto codificado | Bytes recuperados |
| Base64URL | Variante apta para URL | Bytes recuperados sin ambigüedad |

## Caso 1: Quiero demostrar que un texto no ha cambiado

### Datos de laboratorio

| Parámetro | Valor |
|---|---|
| Operación | **Utilidades > Hash y CRC32** |
| Formato del payload | `Texto (UTF-8)` |
| Algoritmo | `SHA-256` |
| Entrada | `CryptoCarver` |
| Salida | `BE3FCD24F9B18B05701A7A57D8A7F365F367775D032CD7EE734C943658873D79` |

1. Abre **Hash y CRC32**, deja `SHA-256` y escribe `CryptoCarver`, sin comillas ni salto final.
2. Pulsa **Calcular hash**.
3. Compara los 64 caracteres del resultado, no solo su prefijo.

![Hash SHA-256 reproducible de CryptoCarver](imagenes/cryptocarver-02-sha256.jpeg)

Como prueba negativa, añade un espacio final: el hash debe cambiar por completo. Un hash detecta diferencias cuando el digest de referencia es confiable; no cifra ni autentica por sí solo a un emisor y no sustituye una KDF de contraseñas.

## Caso 2: Quiero cambiar la representación sin cambiar los bytes

### Datos de laboratorio

| Representación | Valor |
|---|---|
| Texto UTF-8 | `CryptoCarver` |
| Hexadecimal | `43727970746F436172766572` |
| Base64 | `Q3J5cHRvQ2FydmVy` |
| Base64URL | `Q3J5cHRvQ2FydmVy` |

1. Abre **Utilidades > Conversión manual**.
2. Elige `Texto (UTF-8)` como entrada y `Hexadecimal` como salida.
3. Introduce `CryptoCarver` y pulsa **Convertir datos**.
4. Pulsa **Intercambiar** para invertir el recorrido: hexadecimal a UTF-8. Debe recuperarse exactamente el texto original.

![Conversión de UTF-8 a hexadecimal realizada en CryptoCarver](imagenes/cryptocarver-02-conversion-hex.jpeg)

La conversión no cifra: hexadecimal y Base64 son formas de representar bytes. Los mismos selectores tienen Base64URL, Base32, URL y los formatos numéricos heredados BCD y COMP-3; la misma pantalla permite además EBCDIC, orden de bytes por palabra y gzip. Declara siempre página de códigos, tamaño de palabra, signo y escala cuando intervengan sistemas legados.

Pruebas negativas útiles: `437` debe fallar por longitud hexadecimal impar; `é` en UTF-8 debe producir `C3A9`; y un Base64URL que incluya `-` o `_` no debe procesarse como Base64 ordinario.

## Caso 3: Quiero intercalar un hexadecimal de dos filas

Algunos equipos host muestran los nibbles de un campo en dos filas. **Hex comprimido** permite convertir esa forma visual sin transcribir nibble a nibble.

| Campo | Valor de laboratorio |
|---|---|
| Fila 1 | `AFD12` |
| Fila 2 | `CA123` |
| Operación | **Dos filas → Hex** |
| Salida esperada | `ACFAD11223` |

1. Abre **Utilidades > Hex comprimido**.
2. Pega `AFD12` en la primera línea y `CA123` en la segunda.
3. Pulsa **Dos filas → Hex** y conserva las filas junto al valor resultado para poder revisar la conversión.

![Intercalado de dos filas hexadecimales y resultado ACFAD11223](imagenes/cryptocarver-02-compressed-hex.jpeg)

La operación inversa, **Hex → dos filas**, es una comprobación excelente: al aplicarla sobre `ACFAD11223` deben reaparecer las mismas dos filas. No introduzcas separadores, `0x` ni caracteres no hexadecimales.

## Caso 4: Quiero preparar un lote de mensajes para verificar su integridad

El objetivo no es “procesar mucho”, sino no perder el vínculo entre cada entrada y su salida. En **Ejecución por lotes**, el laboratorio de la captura usa dos filas de texto y una **Simulación** de `SHA-256 (UTF-8 → Hex)`.

1. Abre **Utilidades > Ejecución por lotes** y pega o carga un CSV/JSONL con una entrada por registro.
2. Declara el formato común de la columna antes de elegir el algoritmo.
3. Pulsa **Simulación**: debe indicar cuántas filas están listas y cuántas están bloqueadas, sin efectuar operaciones criptográficas ni crear archivos.
4. Con datos aprobados, pulsa **Ejecutar lote** y usa **Exportar resultados…**; conserva identificador, orden, estado y digest por fila.

![Simulación de un lote SHA-256 con dos filas listas](imagenes/cryptocarver-02-batch-dry-run.jpeg)

| Validación | Resultado esperado |
|---|---|
| Salidas | Una por cada entrada procesada |
| Identificador | Conservado para reconciliar el lote |
| Duplicados | Mismo digest solo si los bytes son idénticos |
| Error de formato | Asociado a su fila, nunca convertido de forma silenciosa |

Añade deliberadamente una fila malformada antes de usar un lote real: el informe debe localizarla sin atribuir otro digest a esa fila.

## Caso 5: Quiero repetir una secuencia y entender cada transformación

**Diseñador de procesos** sirve para ver el contrato entre nodos. La captura muestra el flujo inicial **Entrada de consola → SHA-256 → Salida de consola**, validado con **Simulación** para la entrada `CryptoCarver`.

1. Abre **Diseñador de procesos** en el menú lateral.
2. Comprueba que cada enlace conecta formatos compatibles; por ejemplo, texto UTF-8 con un nodo que espere bytes.
3. Escribe una entrada de laboratorio y pulsa **Simulación**. Revisa nodos listos, bloqueados y el número de acciones reales: debe ser cero.
4. Cuando el flujo básico esté estable, elige **Base64** en el **Formato de salida** de la Salida de consola si quieres `Texto → SHA-256 → Base64`; no supongas que una vista hexadecimal es una codificación Base64.

![Simulación del flujo de hash en el Diseñador de procesos](imagenes/cryptocarver-02-process-dry-run.jpeg)

Una simulación valida estructura y parámetros, no sustituye un vector de prueba. Guarda al menos una pareja entrada/salida y la versión de cada nodo antes de automatizar.

## Caso 6: Quiero calcular el hash de un archivo sin cargarlo entero

**Conversión de archivos** permite convertir, comparar, previsualizar y calcular hashes en streaming. Para una evidencia repetible se incluye [archivo-laboratorio.txt](datos/archivo-laboratorio.txt), de 52 bytes.

| Parámetro | Valor |
|---|---|
| Origen | `tutoriales/datos/archivo-laboratorio.txt` |
| Acción | **Hash SHA-256 del archivo (por bloques)** |
| Tamaño | `52` bytes |
| SHA-256 esperado | `B8AF7868261163F054B94F1A167F80EBF0D4177F47C6E3D754B5557B96E6F2D0` |

1. Abre **Utilidades > Conversión de archivos** e indica la ruta del archivo de laboratorio como **Origen**.
2. Pulsa **Hash SHA-256 del archivo (por bloques)**.
3. Verifica simultáneamente digest y tamaño. Si el texto cambia, aunque solo sea el salto de línea final, cambiará el digest.

![Hash streaming del archivo de laboratorio con tamaño y digest](imagenes/cryptocarver-02-file-hash.jpeg)

Para convertir, establece también un destino y los formatos de origen/destino; para comparar, selecciona el segundo archivo y usa **Comparar archivos (streaming)**. Nunca sobrescribas el original en la primera prueba: usa una copia y conserva el hash antes/después.

## Caso 7: Quiero crear un identificador público, no una clave

En **Generador de UUID**, **Generar UUID** crea un UUID v4. El valor de la captura es una evidencia de formato, no un vector repetible: cada ejecución debe producir otro UUID, con un `4` al empezar el tercer grupo.

![UUID v4 generado en CryptoCarver](imagenes/cryptocarver-02-uuid-v4.jpeg)

Usa UUID para correlación, nombres de artefactos o identificadores públicos. No lo uses como clave, token de sesión de alta seguridad, nonce de AES-GCM ni sustituto de aleatoriedad criptográfica con una política concreta.

## Caso 8: Quiero generar bytes aleatorios para un laboratorio

En **Utilidades > Generador aleatorio**, pide una longitud de bytes, no “un número grande”. La captura genera 32 bytes en hexadecimal; su contenido es necesariamente no reproducible y solo acredita la longitud y la interfaz.

| Quiero generar | Longitud habitual | Regla de seguridad |
|---|---:|---|
| Clave AES-128 | 16 bytes | Secreta e impredecible |
| Clave AES-256 | 32 bytes | Secreta e impredecible |
| Nonce AES-GCM | 12 bytes | Único por clave; no necesita ser secreto |
| Sal de KDF | 16 bytes o más | Aleatoria y almacenada con el derivado |

![Generación de 32 bytes aleatorios en hexadecimal](imagenes/cryptocarver-02-random-32.jpeg)

Etiqueta cada valor por finalidad y entorno. Una clave no debe reutilizarse como nonce, IV, sal o identificador. Para una receta reproducible documenta longitud, algoritmo de destino y política de almacenamiento, nunca el secreto.

## Caso 9: Quiero validar una captura, no proteger datos

En **Utilidades > Dígitos de control**, usa Luhn para la base `7992739871`.

| Campo | Resultado |
|---|---|
| Base | `7992739871` |
| Dígito de control | `3` |
| Número completo | `79927398713` |

1. Selecciona `Luhn (Mod 10)`.
2. Introduce `7992739871` y pulsa **Calcular**.
3. El resultado debe mostrar **Número completo** `79927398713` y **Dígito de control** `3`.
4. Usa **Validar** con el número completo; cambiar un dígito debe invalidarlo.

![Cálculo Luhn de 7992739871 y resultado 79927398713](imagenes/cryptocarver-02-luhn-calculado.jpeg)

Luhn detecta errores de captura y algunas transposiciones. No aporta autenticidad ni confidencialidad: para resistir manipulaciones usa HMAC, CMAC o una firma digital.

## Caso 10: Quiero comprobar un cálculo de protocolo

Los campos de **Aritmética modular** se introducen en hexadecimal. Para verificar el ejemplo decimal `17^23 mod 97 = 7`, escribe `11`, `17` y `61` respectivamente.

| Campo | Valor hexadecimal | Valor decimal |
|---|---:|---:|
| Operación | Potencia `(a^b) mod m` | — |
| A | `11` | 17 |
| B | `17` | 23 |
| Módulo | `61` | 97 |
| Resultado | `7` | 7 |

![Exponenciación modular ejecutada con resultado 7](imagenes/cryptocarver-02-modular-exponentiation.jpeg)

Conserva operación, base numérica, operandos y módulo. Un número decimal interpretado como hexadecimal entrega un resultado matemáticamente válido, pero para un protocolo equivocado. El módulo debe ser positivo y nunca cero.

## Caso 11: Quiero reutilizar una evidencia sin perder su contexto

**Clipboard Shelf** funciona como cuaderno de laboratorio de la sesión. En la captura se guardó la aritmética modular del caso anterior: el informe, de clase **Público**, y por separado los dos operandos y el módulo, de clase **Sensible**, cada uno con su etiqueta, su origen, su formato y su vista previa.

![Clipboard Shelf con el resultado modular clasificado y contextualizado](imagenes/cryptocarver-02-clipboard-shelf.jpeg)

1. Ejecuta una operación y pulsa **Shelf** debajo del resultado: se guardan el resultado y sus valores.
2. Abre **Shelf** en la cabecera, o **Utilidades > Clipboard Shelf** para ver la tabla completa.
3. Comprueba **Origen**, **Formato**, **Clase** y vista previa. Para reutilizar un valor, ve a la operación de destino y elígelo en **Usar desde Shelf**, junto al campo.
4. Añade etiquetas y notas que describan propósito y entorno; no copies secretos a una entrada pública.

El Shelf puede contener datos de sesiones anteriores. Revisa la clasificación antes de exportar, compartir, comparar o pegar un valor en otro módulo.

## Caso 12: Quiero saber qué contiene un PEM antes de convertirlo

Esta herramienta entiende PEM, DER, JWK, OpenSSH y PKCS#12. Para este tutorial se incluye una [clave pública PEM de laboratorio](datos/clave-publica-laboratorio.pem); no contiene parte privada.

1. Abre **Utilidades > Formatos clave y certificado**.
2. Pega el contenido del PEM y pulsa **Detectar y analizar**.
3. Comprueba los resultados de la detección: `PEM SPKI Public Key`, `RSA`, `2048 bits`, sin clave privada, y el fingerprint SHA-256.
4. Si conviertes a DER o JWK, vuelve a detectar el resultado y verifica que representa la misma clave pública antes de usarlo en otra operación.

![Formatos clave y certificado: análisis de una clave pública RSA PEM de 2048 bits](imagenes/cryptocarver-02-workbench-pem.jpeg)

`-----BEGIN PUBLIC KEY-----` suele contener SubjectPublicKeyInfo; `-----BEGIN PRIVATE KEY-----` suele ser PKCS#8. La cabecera orienta, pero el análisis estructural determina el tipo real. Nunca conviertas una clave privada a JWK o texto plano sin confirmar el destino y la política de exposición.

## Caso 13: Quiero inspeccionar un sobre criptográfico antes de intentar abrirlo

El **Inspector de Crypto Envelope** no consume un PEM directamente: su contrato es un sobre CryptoCarver `CCE-1` en JSON o forma compacta `CCE1.…`. Por ello el PEM se usa en la herramienta del caso anterior y aquí se usa un CCE-1 válido, reproducible y sin secreto.

```json
{
  "envVersion": "CCE-1",
  "alg": "RSA-OAEP-256",
  "kid": "lab-recipient-01",
  "keyVersion": 1,
  "kcv": "A1B2C3",
  "createdAt": "2024-01-01T00:00:00Z",
  "ivNonceHex": "A1B2C3D4E5F60708",
  "aadHex": "54455354",
  "ciphertextB64": "AQIDBAUGBwgJCgsMDQ4PEA==",
  "extensions": {"purpose": "generic-tutorial"}
}
```

1. Abre **Utilidades > Inspector de Crypto Envelope** y pega el JSON.
2. Pulsa **Inspeccionar**, sin aportar aún una clave privada.
3. Verifica versión, algoritmo `RSA-OAEP-256`, `kid`, versión de clave, KCV, nonce, AAD y tamaño de ciphertext (`16 bytes`).
4. Solo después de validar receptor, perfil y algoritmo debe considerarse **Desenvolver** con la clave privada correcta. El sobre de este caso es estructural y no pretende poder desenvolverse.

![Inspector de Crypto Envelope con un CCE-1 válido y metadatos completos](imagenes/cryptocarver-02-envelope-inspector.jpeg)

Inspeccionar primero permite rechazar algoritmos, destinatarios o versiones inesperadas antes de operar con una clave. No confundas esta lectura de metadatos con la validación criptográfica de que el ciphertext procede de un emisor autorizado.

## Caso 14: Quiero comprobar un timestamp o dar formato a un JSON

**Conversor de Epoch** y **Formateador JSON** son utilidades rápidas de ventana emergente: no participan en una operación criptográfica, pero ayudan a preparar o revisar entradas (por ejemplo, un `exp`/`iat` de un JWT del [tutorial de JOSE](09-jose.md), o el cuerpo de una petición antes de firmarla).

1. Abre **Herramientas > Conversor de Epoch** en la barra de menús. Se abre ya con el instante actual (segundos desde epoch) convertido a UTC ISO-8601.
2. Escribe `1700000000` en **Marca de tiempo Unix (segundos)** y pulsa **Convertir**. El resultado debe ser `2023-11-14T22:13:20Z`.
3. Abre **Herramientas > Formateador JSON** y pega:

```json
{"kid":"lab-01","alg":"HS256","exp":1700000000}
```

4. Pulsa **Formatear**. La salida debe ser el mismo objeto indentado con dos espacios y las claves en el mismo orden.

### Prueba negativa

- En el Conversor de Epoch, escribe `no-es-un-numero` y pulsa **Convertir**: el campo de resultado debe mostrar `Entrada no válida`, no un instante inventado.
- En el Formateador JSON, borra la última llave de cierre `}` y pulsa **Formatear**: la salida debe empezar por `JSON no válido:` seguido del motivo de parseo, nunca un JSON truncado silenciosamente.

Ambas herramientas registran la operación en el histórico (`Conversor de Epoch`, `Formateador JSON`) pero no conservan el contenido introducido como detalle reutilizable; si necesitas evidencia del valor exacto, cópialo aparte antes de cerrar la ventana.

## Diagnóstico rápido

| Síntoma | Causa probable | Qué comprobar |
|---|---|---|
| SHA-256 distinto | Byte extra, charset o formato diferente | Longitud, salto final y bytes hexadecimales |
| Hexadecimal rechazado | Dígitos impares o carácter no hexadecimal | Pares `00`–`FF`, sin `0x` ni espacios |
| Base64 no decodifica | Alfabeto, padding o variante incorrecta | Base64 frente a Base64URL |
| Lote incompleto | Fila malformada o filtro aplicado | Recuento e identificadores de entrada |
| Fingerprint cambió | No es la misma clave pública | Tipo de contenedor y algoritmo |
| Sobre no se abre | Receptor, perfil OAEP o clave incorrectos | `kid`, algoritmo, versión, KCV y perfil |

## Checklist antes de continuar con criptografía

- [ ] Sé qué bytes exactos entran en la siguiente operación.
- [ ] He declarado la representación y no solo el “texto”.
- [ ] Tengo una entrada y salida de referencia reproducibles, o he marcado el valor como aleatorio.
- [ ] He probado una entrada deliberadamente incorrecta.
- [ ] Los datos aleatorios tienen finalidad, longitud y etiquetas distintas.
- [ ] No he confundido codificación, compresión, checksum, hash y cifrado.
- [ ] El histórico, Shelf y las exportaciones no conservan secretos.

## Límites de estas herramientas

Las utilidades genéricas preparan, observan y comprueban datos; no sustituyen una política criptográfica. Un hash no es una firma, un checksum no es un MAC, Base64 no es cifrado y una conversión válida no prueba que otro sistema interprete los bytes con el mismo perfil. Cuando intervengan claves, certificados, PIN o material de pago, continúa con el tutorial específico y valida el contrato de seguridad completo.
