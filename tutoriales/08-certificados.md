# Tutorial: Certificados, CSR, cadenas y contenedores

![Sección de certificados y CMS](imagenes/cryptocarver-08-certificados.jpeg)

## Qué quiero hacer

| Objetivo | Módulo | Evidencia que debo guardar |
|---|---|---|
| Crear identidad de prueba | Generar certificado / Generar CSR | Subject, SAN, clave, algoritmo y huella |
| Emitir una identidad | Emitir certificado desde CSR | CSR, emisor, serie, extensiones y periodo |
| Aceptar un certificado externo | Validar certificado / Cadena de certificados | Cadena, trust anchor, fecha, usos y revocación |
| Confirmar que dos certificados son el mismo | Comparar certificados | Diferencias de sujeto, serie, validez, SAN y huella de la clave pública |
| Firmar o cifrar un archivo | Operaciones CMS / PKCS#7 | Perfil, contenido, destinatario y resultado de validación |

Un certificado no es una cuenta de usuario ni una autorización completa: es una declaración firmada sobre una clave. La política de confianza decide cuándo se acepta.

Un certificado vincula una identidad con una clave pública. Validarlo exige más que comprobar su firma.

## Caso 1: Certificado autofirmado de laboratorio

| Campo | Valor sugerido |
|---|---|
| CN | lab.cryptocarver.local |
| Organización | CryptoCarver Lab |
| País | ES |
| Validez | 30 días |
| Tipo de clave | RSA-2048 |
| Firma | SHA256withRSA |
| SAN DNS | lab.cryptocarver.local |

1. Abre **Generar certificado** y completa la tabla.
2. Genera certificado y clave.
3. Guarda la privada en un entorno protegido.
4. Abre **Analizar certificado** y comprueba sujeto, emisor, serie, validez, SAN, usos y fingerprint.

Autofirmado significa que sujeto y emisor son el mismo; no significa confianza automática.

### Entrada reproducible

En la aplicación, usa CN `lab.cryptocarver.local`, RSA-2048, SHA256withRSA y SAN DNS `lab.cryptocarver.local`. Después de escribir los campos, pulsa **Generar certificado**. Para ensayar una solicitud en vez de un certificado, pulsa **Generar CSR**: se obtiene una PKCS#10 y una clave privada de laboratorio; la privada no se debe pegar en documentación ni entregar a la CA.

![Certificado autofirmado de laboratorio](imagenes/cryptocarver-08-certificado-generado.jpeg)

![Generación de CSR con clave RSA de laboratorio](imagenes/cryptocarver-08-csr-generado.jpeg)

Comprueba en **Analizar certificado** que el SAN contiene el nombre usado por el cliente. En TLS moderno, el CN por sí solo no sustituye el SAN.

## Caso 2: CSR y emisión

1. En **Generar certificado**, pulsa **Generar CSR** con el SAN del servidor. Si ya tienes un par en [Claves](05-claves.md), llévalo con **Usar en… → Usar para certificado / CSR**.
2. Crea la CA: otro certificado autofirmado con **Generar como CA raíz de laboratorio (CA:TRUE, keyCertSign)** marcado.
3. En **Emitir certificado desde CSR**, pega el CSR, el certificado de la CA y su clave, elige el perfil **Servidor TLS** y pulsa **Emitir certificado de laboratorio**.
4. Comprueba que la pública del certificado coincide con la del CSR.
5. Verifica BasicConstraints y KeyUsage del emisor y del emitido.

La CA debe ser CA:TRUE y keyCertSign. Un certificado final normalmente es CA:FALSE.

![Caso 2: certificado emitido por la CA de laboratorio a partir del CSR](imagenes/cryptocarver-08-certificado-emitido.jpeg)

### Cómo decidir las extensiones

| Tipo de certificado | BasicConstraints | KeyUsage / EKU orientativo |
|---|---|---|
| Raíz o intermedia | CA:TRUE | keyCertSign y cRLSign |
| Servidor TLS | CA:FALSE | digitalSignature y keyEncipherment; serverAuth |
| Firma de código/documento | CA:FALSE | digitalSignature y EKU específico |

No conviertas un certificado final en CA ni uses una CA para autenticación de servidor sólo porque la firma criptográfica sea válida.

## Caso 3: Validar una cadena

1. Abre **Cadena de certificados** y pega, uno tras otro, el certificado final, los intermedios y la raíz.
2. Si tienes CRL, pégalas en **CRL opcionales (secuencia PEM)**.
3. Pulsa **Validar cadena**.
4. Revisa el ancla de confianza, la longitud de la ruta y la revocación, que sin CRL queda **Sin evaluar**.

![Caso 3: cadena válida del certificado emitido hasta la CA de laboratorio](imagenes/cryptocarver-08-cadena-validada.jpeg)

Un certificado puede tener firma válida y aun así fallar por expiración, nombre, uso o raíz no confiable.

### Pruebas negativas

1. Usa un certificado fuera del periodo `notBefore/notAfter`, como el caducado del caso 4: debe fallar por tiempo.
2. Elimina un intermedio: la ruta debe quedar incompleta.
3. Usa un trust anchor distinto: puede verificar una firma individual y fallar la confianza de cadena.
4. Solicita un nombre SAN no incluido: la identidad de servidor debe resultar no válida.
5. Ante CRL/OCSP desconocido o timeout, aplica la política de fallo cerrado; nunca conviertas indeterminado en bueno.

## Caso 4: Comparar dos certificados campo a campo

**Comparar certificados** decodifica dos PEM X.509 y lista cada diferencia («Distinto: campo», con el valor del primero y del segundo) de titular, emisor, serie, `notBefore`/`notAfter`, algoritmo de firma, huella SHA-256 de la clave pública, `BasicConstraints`, `KeyUsage` y SAN. Úsalo para responder "¿es exactamente este certificado el que se emitió?" antes de aceptar un reemplazo, una renovación o un archivo que dice ser el mismo que ya conocías.

Para el ejercicio hay dos certificados autofirmados de laboratorio en [datos/](datos/): [certificado-laboratorio-comparacion-a.pem](datos/certificado-laboratorio-comparacion-a.pem) y [certificado-laboratorio-comparacion-b.pem](datos/certificado-laboratorio-comparacion-b.pem). Comparten emisor tipo (CN de laboratorio, misma O y C) pero tienen sujeto, clave, serie y periodo de validez distintos. El A es válido hasta el 1 de diciembre de 2036 y el B, hasta el 15 de diciembre de 2037.

Hay un tercero, [certificado-laboratorio-caducado.pem](datos/certificado-laboratorio-caducado.pem), que venció el 9 de septiembre de 2026. Es la versión anterior del A, con la misma clave: sirve para ver un rechazo por fechas y para reconocer una renovación.

1. Abre **Certificados > Comparar certificados**.
2. Pega `certificado-laboratorio-comparacion-a.pem` en **Primer certificado (PEM)** y `certificado-laboratorio-comparacion-b.pem` en **Segundo certificado (PEM)**.
3. Pulsa **Comparar certificados**. El informe debe listar como mínimo **Distinto: Titular**, **Número de serie**, **Válido desde**, **Válido hasta**, **SHA-256 de la clave pública** y **Nombres alternativos**, además del SHA-256 completo de cada certificado.

![Caso 4: diferencias entre dos certificados de laboratorio](imagenes/cryptocarver-08-comparar-certificados.jpeg)

### Prueba negativa

Copia el mismo archivo (`certificado-laboratorio-comparacion-a.pem`) en ambos campos y pulsa **Comparar certificados**: el informe debe cambiar a «Sin diferencias en los campos revisados.», sin listar ninguna. Si ves diferencias con el mismo archivo pegado dos veces, revisa que no haya un salto de línea o espacio final distinto entre los dos pegados: el comparador trabaja sobre los campos decodificados, no sobre el texto PEM, así que un resultado idéntico exige que ambos PEM decodifiquen a la misma estructura.

### Reconocer una renovación y un certificado caducado

1. Compara `certificado-laboratorio-caducado.pem` con `certificado-laboratorio-comparacion-a.pem`: solo deben cambiar el número de serie y las dos fechas de validez. Mismo sujeto y misma clave: es una renovación.
2. En **Validar certificado**, pega el caducado en **Certificado (PEM)** y también en **Certificado emisor (opcional)**, porque es autofirmado. Debe dar **No válido** por caducado, aunque la firma salga como **Verificada**.
3. Repite con el A en los dos campos: el resultado pasa a **Válido**.

![Caso 4: certificado caducado con la firma correcta](imagenes/cryptocarver-08-certificado-caducado.jpeg)

## Caso 5: CMS SignedData

Usa **Operaciones CMS / PKCS#7** para firmar un archivo pequeño.

- Attached incluye el contenido.
- Detached exige proporcionar el contenido original al verificar.
- El certificado puede ir incluido, pero la confianza se evalúa aparte.

Abre **Inspector CMS** para revisar signerInfo, digest, atributos firmados, certificados y encapsulatedContentInfo.

![Caso 5: CMS SignedData adjunto](imagenes/cryptocarver-16-cms-signed-attached.jpeg)

### Receta: firmar una orden adjunta

Usa un archivo pequeño, por ejemplo una orden UTF-8, y elige SignedData attached. Guarda el CMS y verifica sin proporcionar contenido externo. Repite en detached: el verificador debe recibir exactamente los mismos bytes de la orden. Cambiar incluso un salto de línea debe invalidar la firma detached.

## Caso 6: EnvelopedData

CMS cifra una clave de contenido para uno o más destinatarios. Cada destinatario usa su privada para recuperar la clave simétrica. Es cifrado híbrido, no RSA aplicado al archivo completo.

Para cada destinatario, revisa que el certificado esté destinado al cifrado o transporte de clave y que el identificador del destinatario sea el esperado. Desencriptar con una privada que produce bytes no confirma por sí mismo que esos bytes pertenezcan al negocio: la autenticación del contenido debe formar parte del protocolo.

![Caso 6: CMS EnvelopedData para un destinatario](imagenes/cryptocarver-16-cms-envelopeddata.jpeg)

## PAdES y ASiC-S

PAdES firma el PDF preservando su estructura incremental. ASiC-S empaqueta un payload y firma detached. Ambos están marcados como experimentales: valida con herramientas externas antes de interoperar.

No edites el PDF firmado de forma que reescriba su estructura incremental. En ASiC-S conserva el payload y manifiesto que se validaron; extraer y volver a comprimir puede alterar los bytes que cubre la firma.

![PAdES Baseline-B](imagenes/cryptocarver-18-pades-baseline-b.jpeg)

![ASiC-S con CAdES](imagenes/cryptocarver-18-asic-s.jpeg)

## Revocación

CRL y OCSP aportan estado, pero debes registrar instante, fuente, freshness y política ante estado desconocido. No conviertas un timeout de red en “válido”.

## Checklist

- Fingerprint verificado por canal fiable.
- SAN, no solo CN.
- KeyUsage/EKU adecuados.
- Cadena completa y trust anchor explícito.
- Fecha y revocación evaluadas.
- Clave privada separada del certificado público.
- El propósito de la clave y las extensiones coinciden con el uso real.
- Resultado de integridad separado de confianza, nombre y revocación.
