# ICSF / CCA: comparador de inventarios (antes / después)

Compara dos inventarios del analizador por lotes guardados en momentos distintos
(por ejemplo, antes y después de una migración de CKDS) y dice qué se ha añadido,
quitado o cambiado. No toca los analizadores ni la lógica criptográfica: trabaja
solo con los códigos de veredicto que el lote ya produce.

Código: `com.cryptocarver.crypto.icsf.diff` (núcleo, sin dependencias de JavaFX) y
`ui/IcsfInventoryCompareController` + `fxml/icsf_compare.fxml` (panel).

## Contrato de la instantánea

Esquema `cryptocarver.icsf-inventory-snapshot`, versión `1`. Claves ordenadas,
salida con sangrado y estable.

```json
{
  "entries": [
    {
      "fields": {
        "ALGORITHM": "DES",
        "EFFECTIVE_STRENGTH": "112",
        "EXPORTABLE": "EXPORTABLE",
        "FAMILY": "DES_EXTERNAL",
        "FINDINGS": "BYTE59-FUERA-DE-TABLA;DES-56-BITS",
        "KEY_LENGTH": "DOUBLE",
        "KEY_TYPE": "IMPORTER",
        "MATERIAL": "ENCRYPTED",
        "SCOPE": "EXTERNAL",
        "WARNINGS": "0",
        "WRAPPING": "ECB"
      },
      "id": "INV.KEY.01",
      "index": 1,
      "status": "OK"
    }
  ],
  "generated": "2026-12-03 10:15:00",
  "origin": "inferir",
  "schema": "cryptocarver.icsf-inventory-snapshot",
  "schemaVersion": 1
}
```

(Los valores de `fields` son ilustrativos: son los códigos canónicos de
`InventoryRow`, no texto traducido.)

- `id`: la etiqueta declarada del token (`LABEL|hex`), recortada; vacía si no hay.
- `status`: `OK` o `ERROR`, como en `InventoryRow`.
- `fields`: solo las columnas FAMILY, SCOPE, ALGORITHM, KEY_TYPE, KEY_LENGTH,
  EFFECTIVE_STRENGTH, MATERIAL, WRAPPING, EXPORTABLE, WARNINGS y FINDINGS.
  **Nunca** los bytes del token, hex, Control Vector, TVV, MKVP ni `BYTES`.
- `FINDINGS`: códigos estables de `FindingCode`, ordenados y separados por `;`
  (`-` si no hay). En el lote salen en el orden en que los detecta el análisis;
  en la instantánea se ordenan para que la comparación sea por conjuntos.
- `index`: posición en el lote original; informativa, nunca se usa para emparejar.
- Un fichero con otro `schema` o con `schemaVersion` distinto de 1 se rechaza con
  un error claro: no se reconcilia en silencio. Una columna desconocida en
  `fields` se ignora con un aviso; una entrada sin `status` o sin `fields` se trata
  como ilegible, también con aviso.

La instantánea contiene **identificadores de inventario (etiquetas)**: trátala
con el cuidado de esos nombres, aunque no lleve tokens.

## Reglas de emparejamiento

Se empareja **solo por `id`**. Nunca por bytes, hash del token ni parecido entre
campos. La comparación de ids es exacta tras `strip()` y **sensible a mayúsculas**:
`INV.KEY.01` e `inv.key.01` son entradas distintas; suponer que son la misma sería
decidir por cuenta propia que una clave se ha renombrado.

| Categoría | Cuándo |
|---|---|
| `ADDED` | Solo después, y legible. |
| `REMOVED` | Solo antes, y legible. |
| `CHANGED` | En ambos lados, legible, con algún veredicto distinto. |
| `UNCHANGED` | En ambos lados, legible, todo igual. |
| `AMBIGUOUS` | Id vacío en cualquier lado, o id repetido en un lado: todas las entradas con ese id, de ambos lados, quedan ambiguas con un aviso. Nunca se convierten en alta o baja. |
| `UNREADABLE` | Estado `ERROR` en cualquiera de los lados de un emparejamiento, o presente solo como `ERROR`. No es una baja: no poder leer una entrada no dice si la clave sigue. |

`CHANGED` lleva la lista de `FieldChange(column, before, after)` y, para
FINDINGS, los códigos aparecidos y desaparecidos (diferencia de conjuntos).
Marca de **prioridad**: cambio de ALGORITHM, KEY_TYPE o EXPORTABLE, o que
aparezca o desaparezca un código de hallazgo.

El resultado no depende del orden de las filas: se ordena por (categoría, id) con
un desempate que solo mira contenido. Todo son códigos canónicos; el idioma solo
interviene al mostrar o exportar.

## Perfiles de exportación

| Perfil | Contenido |
|---|---|
| `SHAREABLE_SUMMARY` (por defecto) | Solo agregados: conteos por categoría, cambios por columna, códigos de hallazgo aparecidos o desaparecidos con su conteo, número de avisos. **Sin ids** ni valores. Lleva la línea de perfil («no es anonimización: aplican las reglas de clasificación»). |
| `LOCAL_DETAIL` | Añade ids, valor anterior y nuevo de cada columna cambiada, notas de cada entrada y los avisos. Marcado como tal; la UI pide confirmación antes de guardarlo. |

Ambos incluyen la nota: la comparación comprueba la coherencia del informe; no
prueba que el cambio sea legítimo ni que el inventario esté completo. El CSV usa
UTF-8 con BOM y `;`, como el del lote, con cabeceras y códigos canónicos.

## Uso en la interfaz

1. En el panel de lote, **Guardar instantánea (.json)…** tras analizar.
2. En **ICSF / CCA Inventory Comparison** (botón «Comparar inventarios» de la
   cabecera, o el buscador): en cada lado, **Cargar instantánea…** o **Usar lote
   actual**, y **Comparar**.
3. Resumen por categoría, tabla filtrable, detalle campo anterior → nuevo y avisos.
4. Exportar TXT o CSV con el selector de perfil.

## Limitaciones

- Solo ve lo que el lote ya calculó: no reanaliza tokens ni los compara por bytes.
- Un id que cambia de nombre se verá como baja más alta; no hay emparejamiento
  aproximado a propósito.
- Sin etiquetas el comparador no puede hacer nada útil (todo es ambiguo): hay que
  analizar el lote con `LABEL|hex`.
- Los códigos de hallazgo son los del catálogo de cada versión: comparar
  instantáneas de versiones muy distintas puede mostrar hallazgos «nuevos» que son
  solo reglas nuevas.
- La instantánea no está firmada: no demuestra que no se haya editado a mano.
