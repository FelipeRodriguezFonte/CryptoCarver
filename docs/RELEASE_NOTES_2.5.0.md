# CryptoCarver 2.5.0

**Fecha:** 24 de diciembre de 2026

Interfaz rehecha, 21 operaciones nuevas y lo guardado con la 2.4.0 sigue sirviendo.

## Qué cambia al abrirla

- **Una operación por página:** a la izquierda lo que entra, a la derecha lo que sale. Un solo menú lateral
  con la búsqueda arriba.
- **«Cargar ejemplo»** rellena casi cualquier página con datos de laboratorio que funcionan.
- **«Usar en…»** lleva un resultado al campo donde hace falta y **«Explicar»** lo muestra paso a paso.
- **Pegar y reconocer:** Inicio dice qué es un dato pegado y propone qué hacer con él.
- **Español o inglés de principio a fin**, incluidos los informes y los errores. Tema oscuro completo.
- Los resultados hexadecimales salen sin espacios; «Con espacios» solo cambia cómo se ven.

## Nombres nuevos

| En la 2.4.0 | En la 2.5.0 |
|---|---|
| Genérico | Utilidades |
| Autenticación | Firmas y MAC |
| Inicio rápido | Inicio |

Ninguna operación ha desaparecido, y el buscador (⌘K) las encuentra en español y en inglés.

## Operaciones nuevas

- **Wallet y eIDAS:** SD-JWT VC, mdoc / mDL, Token Status List, SCA y OpenID4VP, perfiles de certificado
  eIDAS, listas de confianza, CBOR y validación AdES.
- **Claves de HSM:** Thales Key Block, LMK variante, Atalla Key Block y comandos host de payShield.
- **Pagos:** mensajes ISO 8583 y autenticación EMV sin conexión (SDA, DDA y CDA).
- **ICSF / CCA:** comparación de inventarios y usos TR-31 en los que puede salir cada clave.
- **Cifrado:** FPE (FF1 y FF3-1).
- **Con entrada propia en el menú:** UUID, gestión de CRL, Utilidades de PIN y demo de KEM.

El detalle está en el [CHANGELOG](../CHANGELOG.md).

## Si vienes de la 2.4.0

No hay que migrar nada. Se ha creado cada archivo con la 2.4.0 y se ha abierto con la 2.5.0:

| Datos | Resultado |
|---|---|
| Preferencias, favoritos, TSA, almacenes de confianza y perfiles PKCS#11 | Se conservan |
| Histórico, sesiones guardadas, Shelf y Laboratorio de claves | Se abren |
| Configuraciones de pantalla exportadas | Se importan. En «Firmar XML» no vuelve el XML ya firmado, que es un resultado |
| Procesos `.cfprocess.json` | Se abren |
| Recetas | Mismo formato |
| Plantillas personales | Se recuperan las que sigan en el archivo |

- **Plantillas personales:** la 2.4.0 no las leía al arrancar y, al guardar una nueva, borraba las anteriores.
  Vuelven las de la última vez que se guardó alguna; las ya borradas no se pueden recuperar.
- **Claves RSA, ECDSA, DSA y EdDSA exportadas como configuración:** la 2.4.0 no guardaba en ese archivo ni la clave ni
  su tamaño, así que no hay nada que recuperar. La 2.5.0 los guarda; la clave privada, solo si el archivo
  se cifra con contraseña.
- **Sesiones guardadas:** los secretos solo se guardan si se pone una contraseña. Las sesiones antiguas que los
  tenían en claro siguen abriéndose; la aplicación avisa y ofrece quitarlos.

### Volver a la 2.4.0

Copia antes la carpeta `.cryptocarver` de tu usuario. La 2.4.0 lee el histórico y las sesiones de la 2.5.0, pero no
los secretos cifrados con contraseña ni las operaciones nuevas, rechaza la mayoría de las configuraciones de
pantalla exportadas y, al guardar sus preferencias, pierde las que no conoce.

## Plataformas

| Sistema | Comprobado |
|---|---|
| macOS, Apple Silicon | Pruebas automáticas y arranque de la aplicación empaquetada |
| Linux x86_64 | Pruebas automáticas. El paquete no se ha probado a mano |
| Linux arm64 | Solo se construye el paquete |
| Windows | Sin comprobar en esta versión |

Los paquetes no van firmados ni notarizados.

## Alcance

CryptoCarver es una herramienta de desarrollo, pruebas, formación y diagnóstico. No se debe usar con claves ni
datos de producción.
