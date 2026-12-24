# Cómo se usa OpenSpec en este proyecto

Todo cambio de comportamiento pasa por OpenSpec antes de tocar código. La especificación vigente está en `openspec/specs/`. Cada cambio vive en `openspec/changes/<nombre>/` mientras se trabaja, y en `openspec/changes/archive/<fecha>-<nombre>/` cuando termina. Los artefactos se escriben en español.

## Orden de uso

| Paso | Comando o skill | Qué produce | Quién decide |
|---|---|---|---|
| 1. Explorar (opcional) | `openspec-explore` | Preguntas y opciones, sin archivos | El dueño aclara alcance |
| 2. Proponer | `openspec-propose <nombre>` | `proposal.md`, `specs/**/spec.md` (deltas), `design.md` y `tasks.md` | El dueño revisa y aprueba el plan |
| 3. Validar el plan | `openspec validate <nombre> --strict` | Sin errores | — |
| 4. Ajustar el plan (si hace falta) | `openspec-update-change <nombre>` | Artefactos coherentes entre sí | El dueño confirma cada ajuste |
| 5. Implementar | `openspec-apply-change <nombre>` | Código y pruebas. Cada tarea se marca `[x]` solo cuando su prueba pasa | — |
| 6. Verificar | Pruebas del área, luego `mvn -o verify` completo | 0 fallos | — |
| 7. Revisión de seguridad | Skill `security-audit`, modo revisión de un cambio | Hallazgos corregidos o abiertos como issue | El dueño aprueba lanzar la revisión |
| 8. Archivar | `openspec-archive-change <nombre>` | Specs principales sincronizadas y cambio en `archive/` | El dueño aprueba archivar |
| 9. Commit y push | `git commit` con el formato de abajo | Un commit por cambio | El dueño pide el commit |

Reglas de cada paso:

- **Proponer** solo planifica: no se toca código en el mismo paso.
- **Implementar** se detiene y pregunta si una tarea pide algo que la spec no dice. No se recorta el alcance en silencio.
- **Verificar** nunca corre dos Maven a la vez sobre el mismo árbol. La suite completa tarda más de una hora.
- **Archivar** pasa primero los deltas a `openspec/specs/` y después corre `openspec validate --specs`. Si algo no calza, no se mueve el cambio.

## Estructura de un cambio

```
openspec/changes/<nombre>/
├── proposal.md        Por qué, qué cambia, capacidades e impacto
├── specs/<área>/<capacidad>/spec.md
│                      ADDED / MODIFIED / REMOVED Requirements con escenarios WHEN/THEN
├── design.md          Decisiones (D1, D2…), alternativas descartadas y riesgos
└── tasks.md           Tareas numeradas con casilla y cómo verificar cada una
```

## Comandos útiles

```powershell
openspec list
```

```powershell
openspec status --change <nombre>
```

```powershell
openspec validate <nombre> --strict
```

```powershell
openspec validate --specs
```

## Cambios archivados

La historia de los cambios, en orden, está en `openspec/changes/archive/`. El README principal tiene la tabla con lo que agregó cada uno.

## Pendientes

Lo que queda por hacer se registra como issue en GitHub, con la etiqueta `openspec` si necesita un cambio nuevo. Al empezar ese cambio, su `proposal.md` cita el issue y el commit que lo cierra usa `Closes #<número>`.
