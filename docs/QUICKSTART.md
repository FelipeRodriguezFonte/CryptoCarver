# Inicio rápido de CryptoCarver

CryptoCarver es un laboratorio de criptografía de escritorio. Esta guía propone
recorridos cortos y repetibles; trabaja siempre con datos de prueba. Los nombres
son los de la interfaz en español; el idioma se cambia en **Ver → Idioma**.

## 1. Arranque

Desde el árbol de fuentes:

```bash
./run-modern.sh
```

También se puede abrir el JAR generado con `java -jar target/cryptocarver-<version>.jar`.
Para consultar la versión sin iniciar la interfaz: `java -jar target/cryptocarver-<version>.jar --version`.
**Ayuda → Acerca de** y **Ayuda → Diagnóstico** indican además si el build es
de canal `laboratory`, `stable` o `experimental`.

Las secciones y sus operaciones están en el menú lateral. Con `⌘/Ctrl+K` se busca
cualquiera por su nombre.

## 2. Convertir y comprobar bytes

1. Abre **Utilidades → Conversión manual**.
2. Elige el formato de la entrada, junto a **Datos de entrada**, y el del resultado,
   junto a **Resultado de salida**. Por ejemplo, `486F6C61` de Hexadecimal a texto
   UTF-8 da `Hola`. El resultado cambia mientras escribes; **Convertir datos**
   además lo guarda en el histórico.
3. Para Base64URL usa `SG9sYQ`, la representación sin padding. La herramienta
   valida el formato de forma estricta.
4. Si sospechas que el contenido procede de un host, usa **Herramientas → Inspector
   de bytes** para ver hexadecimal, ASCII y candidatos de charset antes de convertir.

### Hexadecimal comprimido de host

En **Utilidades → Hex comprimido**, pega las dos filas que muestra el host:

```text
AFD12
CA123
```

Pulsa **Dos filas → Hex**: el resultado será `ACFAD11223`. La operación inversa
divide un hexadecimal de longitud par en las dos filas intercaladas. Se rechazan
filas de longitudes distintas o caracteres no hexadecimales.

## 3. Generar y revisar claves

1. En **Claves → Simétricas → Generación de claves**, selecciona DES, 3DES o AES para
   generar material de laboratorio y, si procede, su KCV.
2. En **Claves → Asimétricas**, genera RSA, ECDSA, DSA o EdDSA. Los pares aparecen
   en pestañas pública y privada.
3. Para analizar una clave ya existente usa **Claves → Herramientas → Inspector de
   material de clave**.
4. **Guardar en el HSM simulado / laboratorio…**, en la generación de claves simétricas,
   registra la clave para usarla en cifrados y MAC. El HSM simulado no representa un
   HSM certificado, y el material de las claves no se conserva al cerrar la aplicación.

**Ampliar**, junto al resultado, o **Ver → Ampliar resultado** lo abren en una ventana
independiente. Desde ella puedes buscar, copiar, ajustar las líneas o guardar el
contenido. **Maximizar** aprovecha toda la pantalla; `⌘/Ctrl+F` abre la búsqueda,
`⌘/Ctrl+S` guarda y `Esc` cierra el visor. Para un par asimétrico muestra juntas
ambas partes.

## 4. Firmar XML y usar TSA

1. Ve a **Seguridad XML → Firmar XML (XAdES)** y selecciona el XML, la clave y el
   certificado de laboratorio.
2. En **TSA** elige una de la lista o escribe una URL propia. Las credenciales
   Basic/Bearer solo viven en memoria durante la sesión.
3. Usa **Probar TSA** antes de firmar.
4. En **Seguridad XML → Sello de tiempo RFC 3161**, **Validar token** revisa CMS,
   imprint, EKU `timeStamping` y, opcionalmente, la cadena contra un truststore.
5. Tras validar XAdES, guarda los informes solo si puedes custodiar los datos de
   certificados que contienen.

## 5. Post-cuántica

La sección **Post-cuántica** presenta los nombres normalizados del NIST:
ML-KEM, ML-DSA y SLH-DSA. Para probar la demostración KEM, genera primero un par
ML-KEM en **Generación de claves PQC** y pasa después a la pestaña **Demostración
educativa KEM (Alice y Bob)**: el secreto de Alice solo se muestra después de
desencapsular el texto cifrado de Bob. El benchmark es cancelable y sus resultados son
comparativos de laboratorio, no mediciones de capacidad de producción.

## 6. Pagos y perfiles de laboratorio

El menú **Laboratorio** carga datos de ejemplo para DUKPT, PIN, EMV, TR-31 y Secure
Messaging. **Cargar datos** abre la página de la operación, la limpia, rellena sus campos y
dice qué botón pulsar; **Ejecutar y verificar** calcula y contrasta el resultado con el
vector esperado, sin tocar la página. Los perfiles «no válidos» están para ver el aviso que
dan. Estos vectores no sustituyen pruebas de certificación de redes de pago.

## 7. Histórico, recetas y exportación

- **Histórico → Operaciones recientes** conserva los detalles de cada operación y
  permite comparar dos.
- Elige en **Valores** qué se ve de los secretos antes de exportar una receta. Con
  `REDACTED` los secretos no se incluyen; con `MASKED` se sustituyen por una marca, y
  `FULL_LAB` los conserva para reproducción local.
- **Exportar… → Las seleccionadas…** las guarda como informe, JSON o CSV con esa misma
  visibilidad, y **Copiar informe como Markdown** las deja listas para pegar. Revisa siempre
  el contenido antes de compartirlo.
- **Importar receta** comprueba el fichero y rellena la página de la operación,
  sin ejecutarla. Si la receta tiene varios pasos, carga solo el primero; para encadenar
  operaciones usa el **Diseñador de procesos**. Una receta no debe contener secretos de
  producción.

## Siguiente lectura

- [Guía operativa](GUIA_OPERATIVA_CRYPTOCARVER.md): formatos y operaciones.
- [Catálogo de formatos y charsets](FORMATS_AND_CHARSETS.md): sintaxis y code pages.
- [Límites de laboratorio](LAB_VS_PRODUCTION.md): qué no asume CryptoCarver.
- [Checklist de release](RELEASE_CHECKLIST.md): cómo generar una entrega trazable.
