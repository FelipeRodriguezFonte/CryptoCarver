# Tutoriales prácticos de CryptoCarver

Esta colección documenta la aplicación de escritorio y propone laboratorios reproducibles con entradas, parámetros, salidas, pruebas negativas y diagnóstico.

> CryptoCarver es un laboratorio educativo y de pruebas. No introduzcas claves, PIN, certificados ni datos de producción.

Las versiones maquetadas se generan dentro de [pdfs](pdfs/).

## Cómo orientarse

1. **Menú lateral:** la búsqueda, las secciones y, al abrir una, sus operaciones.
2. **Inicio:** las operaciones recientes y las favoritas.
3. **Cabecera de la página:** sección y operación, con **Limpiar**, **Restablecer** y **Cargar ejemplo**.
4. **Columna izquierda:** lo que entra: datos, claves y parámetros.
5. **Columna derecha:** el resultado, con sus botones de copiar, usar en otra operación y guardar.
6. **Inspector:** madurez, sensibilidad, tamaños y contexto. Se abre cuando lo pides.

El formato se elige junto a cada dato. Claves, IV, nonces, firmas y certificados tienen formatos propios.

> Los tutoriales usan los nombres de la aplicación en español. En las capturas, lo que se genera al azar (claves, IV, firmas, identificadores) será distinto en tu equipo; lo que el texto da como resultado esperado, no.

## Rutas de aprendizaje

### Ruta simétrica

[Generar AES-256](05-claves.md) → [envolver claves con AES-KW/KWP](14-aes-wrap-avanzado.md) → [transportar claves y atributos con TR-31](15-tr31-avanzado.md) → [cifrar con AES-CBC/GCM](03-cifrado.md) → [calcular HMAC/CMAC](04-autenticacion.md) → [exportar receta segura](13-historial.md).

### Ruta asimétrica

[Generar RSA/ECDSA](05-claves.md) → [RSA-OAEP](03-cifrado.md) → [firmar y verificar](04-autenticacion.md) → [emitir certificado](08-certificados.md).

### Ruta de protocolos

[JWT/JWE](09-jose.md), [COSE](10-cose.md), [XAdES/WS-Security](07-seguridad-xml.md) y [CMS/PAdES](08-certificados.md).

### Ruta de pagos

[Generar y validar claves](05-claves.md) → [PIN/CVV/DUKPT/EMV](11-pagos.md) → [histórico sin secretos](13-historial.md).

## Tutoriales por sección

| # | Sección | Tutorial |
|---|---|---|
| 1 | Búsqueda | [Localizar y encadenar operaciones](01-busqueda.md) |
| 2 | Utilidades | [Transformaciones y utilidades](02-operaciones-genericas.md) |
| 3 | Cifrado | [AES, 3DES y RSA-OAEP](03-cifrado.md) |
| 4 | Firmas y MAC | [Firmas digitales, HMAC y CMAC](04-autenticacion.md) |
| 5 | Claves | [Generación, validación y uso](05-claves.md) |
| 6 | Post-cuántica | [KEM y firmas PQC](06-post-cuantica.md) |
| 7 | Seguridad XML | [XAdES, TSA y WS-Security](07-seguridad-xml.md) |
| 8 | Certificados | [CSR, cadenas, CMS, PAdES y ASiC](08-certificados.md) |
| 9 | JOSE | [JWT, JWS, JWE y JWK](09-jose.md) |
| 10 | COSE | [Sign1, Mac0 y Encrypt0](10-cose.md) |
| 11 | Pagos | [PIN, CVV, DUKPT y EMV](11-pagos.md) |
| 12 | ASN.1 | [Decodificar y construir DER](12-asn1.md) |
| 13 | Histórico | [Recetas, sesiones y evidencia](13-historial.md) |
| 14 | AES Key Wrap | [RFC 3394, RFC 5649, vectores e integridad](14-aes-wrap-avanzado.md) |
| 15 | TR-31 / X9.143 | [Bloques de clave, cabeceras y atributos](15-tr31-avanzado.md) |
| 16 | CMS / PKCS#7 | [SignedData, EnvelopedData, CAdES e inspección ASN.1](16-cms-pkcs7.md) |
| 17 | Pagos avanzados | [PIN cifrado, PVV/offset, DUKPT TDES/AES y EMV](17-pagos-avanzado.md) |
| 18 | Firma y contenedores | [PAdES, ASiC-S, CSR y evidencia de revocación](18-pades-asic-s-y-revocacion.md) |
| 19 | TR-34 y PKCS#11 | [Distribución KDH/KRD, transporte RSA y perfiles de token](19-tr-34-pkcs11-y-transporte-rsa.md) |
| 20 | XAdES y WS-Security avanzados | [Firmas XML, validación de confianza, UsernameToken y SOAP firmado](20-xades-y-ws-security-avanzados.md) |
| 21 | Formatos, almacenes y PKCS#11 | [PEM, DER, PKCS#12, inventario y custodia en token](21-formatos-de-claves-almacenes-y-pkcs11.md) |
| 22 | Token PKCS#11 | [Inicializar SoftHSM, generar claves residentes y operar desde CryptoCarver](22-generar-un-token-pkcs11.md) |
| 23 | Herramientas | [Inspector de bytes y codificaciones](23-inspector-de-bytes.md) |
| 24 | Cifrado | [Análisis de un archivo cifrado](24-analizar-un-archivo-cifrado.md) |
| 25 | JOSE a fondo | [JWE y JWK con todas las opciones, JWS/JWT de referencia](25-jose-jwe-y-jwk-referencia-completa.md) |

## Tutoriales avanzados

| Tema | Tutorial |
|---|---|
| AES Key Wrap | [RFC 3394, RFC 5649, vectores oficiales e integridad](14-aes-wrap-avanzado.md) |
| TR-31 / X9.143 | [Versiones B y D, cabeceras, atributos, bloques opcionales e integridad](15-tr31-avanzado.md) |
| Pagos | [PIN cifrado, PVV/offset, DUKPT TDES/AES y EMV](17-pagos-avanzado.md) |
| PAdES y ASiC | [Firma PDF, CAdES, validación y revocación](18-pades-asic-s-y-revocacion.md) |
| TR-34 y PKCS#11 | [Distribución KDH/KRD, transporte RSA y perfiles de token](19-tr-34-pkcs11-y-transporte-rsa.md) |
| XAdES y WS-Security | [Firmas XML, validación, UsernameToken y SOAP con timestamp protegido](20-xades-y-ws-security-avanzados.md) |
| Formatos y PKCS#11 | [PEM, DER, PKCS#12, perfiles de token e inventario seguro](21-formatos-de-claves-almacenes-y-pkcs11.md) |
| Generar token PKCS#11 | [SoftHSM, objetos residentes, inventario, firma y diagnóstico](22-generar-un-token-pkcs11.md) |
| JOSE | [JWE y JWK: algoritmos, serializaciones, multi-destinatario, JWKS y rotación](25-jose-jwe-y-jwk-referencia-completa.md) |

## Cómo usar los ejemplos

- Copia los valores exactamente, sin saltos finales no indicados.
- Revisa bytes y formato antes de comparar salidas.
- Ejecuta siempre la prueba positiva y al menos una negativa.
- Los resultados aleatorios no se comparan por igualdad: se valida tamaño, estructura y round-trip.
- La insignia **Experimental** junto al título marca las funciones que hay que contrastar con otra implementación.

## Rehacer las capturas

Las hace la propia aplicación a partir de los guiones de [capturas](capturas/): cada guion rellena los campos, pulsa los botones, comprueba los valores que cita el texto y guarda las imágenes. Si un valor o un rótulo cambia, el guion falla.

```bash
mvn test -Dtest=TutorialCaptureTool -DtutorialShots=all
```

Para rehacer solo algunos, escribe sus números: `-DtutorialShots=03,11`. Los guiones 19 y 21 necesitan el token del [tutorial 22](22-generar-un-token-pkcs11.md).
