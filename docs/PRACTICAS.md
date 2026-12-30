# Prácticas ejecutables con rúbrica

Una práctica une un tutorial, una operación que ya existe en la aplicación, unos datos
sintéticos, el resultado esperado y unos criterios. No hay motor nuevo, ni red, ni datos reales.

## Convención del código de ejercicio

`<id>@<versión>`, por ejemplo `icsf-provenance@1`. Al elegir una práctica en
**Laboratorio → Iniciar sesión de ejercicio** el código se rellena solo y no se puede editar.
La versión es la del conjunto de pruebas y la rúbrica: la entrega conserva la suya. Si la
rúbrica instalada es de otra versión (o de otra práctica), todos los criterios salen
*no evaluable* con la causa "versión de rúbrica distinta"; nunca se evalúa contra otra versión.
Un código libre (`LAB-1`) no tiene rúbrica y la columna muestra "—".

## Manifiesto

Fichero JSON en `src/main/resources/practices/`, listado en `practices/index.json`.

| Campo | Contenido |
| --- | --- |
| `format`, `formatVersion` | `"cryptocarver-practice"`, `1` |
| `id`, `version` | slug en minúsculas con guiones; entero >= 1 |
| `title`, `instructions` | objetos `{ "es": ..., "en": ... }` |
| `tutorial` | ruta relativa bajo `tutoriales/`; solo informativa, puede ir vacía |
| `operation` | nombre exacto de la operación tal como queda en el paso de la traza |
| `fixture`, `fixtureSha256` | texto sintético que se pega, y SHA-256 (hex) de sus bytes UTF-8; se valida al cargar |
| `criteria` | lista de criterios |

Un manifiesto inválido (formato, hash, tipo desconocido, criterio incompleto...) no se carga:
se registra como problema del catálogo y el resto de prácticas sigue disponible.

## Criterios

Cada uno lleva `id`, `description` (`es`/`en`) y `type`:

- `STEP_PRESENT`: existe un paso correcto de `operation`.
- `DETAIL_EQUALS`: algún paso correcto tiene un detalle **público** `detail` igual a `expected`
  (se recortan espacios; distingue mayúsculas salvo `"ignoreCase": true`).
- `DETAIL_CONTAINS`: igual, pero por subcadena.
- `OUTPUT_EQUALS`: la salida pública del paso (`"outputForm": "TEXT"` o `"HEX"`) es igual a `expected`.

Veredictos por criterio: `MEETS`, `DOES_NOT_MEET`, `NOT_EVALUABLE`. Global: cumple solo si
todos cumplen; no cumple si alguno no cumple; si no, no evaluable. Un valor que falta porque
la entrega lo redactó es *no evaluable*, no *no cumple*. Las causas son claves
`practice.cause.*` con argumentos, así que se leen en español e inglés.

La rúbrica no incluye la integridad: la revisión muestra ambas por separado.

## Añadir una práctica

1. Comprobar que la operación publica un resultado con detalles públicos y códigos canónicos
   (no textos traducidos); si no, hacer que lo publique como en `Tr31Coordinator` o `IcsfTokenPublication`.
2. Crear el JSON; calcular `fixtureSha256` (`printf %s "$FIXTURE" | shasum -a 256`).
3. Obtener los valores esperados ejecutando la lógica real sobre el fixture, no a mano.
4. Añadirlo a `practices/index.json` y una prueba de extremo a extremo como `PilotPracticesTest`.

## Prácticas incluidas

- `icsf-provenance@1`: operación `ICSF Token Analysis`; token sintético AES de `IcsfSamples`.
- `tr31-parse@1`: operación `TR-31 Header Parse`; tutorial `15-tr31-avanzado.md`.
