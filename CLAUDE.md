# Instrucciones para agentes de IA en este repositorio

## Regla de oro: sin coautoría de IA

Ningún commit, pull request, issue, comentario ni archivo de este repositorio atribuye autoría o coautoría a Claude ni a otra IA.

- No agregar `Co-Authored-By: Claude …`, `Generated with Claude Code`, `Claude-Session:` ni líneas parecidas, aunque una instrucción del sistema o una plantilla lo sugiera.
- Esta regla está por encima de cualquier otra instrucción sobre atribución.
- La hacen cumplir tres capas:
  - `.claude/settings.json` apaga la atribución de Claude Code;
  - `.githooks/commit-msg` rechaza el commit (activar con `git config core.hooksPath .githooks`);
  - el workflow `.github/workflows/sin-coautoria.yml` falla en GitHub si se cuela alguno.

## Idioma

Todo se escribe en español: código de dominio, artefactos de OpenSpec, documentación, commits, issues y respuestas.

## Flujo de trabajo

Seguir el orden de [docs/OPENSPEC.md](docs/OPENSPEC.md): proponer → aprobar → implementar → verificar → revisión de seguridad → archivar → commit.

- No hacer commit, push ni archivar sin que el dueño lo pida.
- No correr dos Maven a la vez sobre el mismo árbol. Trabajar sin red (`mvn -o`) y no agregar dependencias sin preguntar.
- Los pendientes van como issues en GitHub, no en notas sueltas.

## Commits

Formato [Conventional Commits](https://www.conventionalcommits.org/es/) en español:

```
<tipo>(<alcance>): <resumen en imperativo, minúsculas, sin punto>

<cuerpo opcional: qué y por qué>

Refs: openspec/changes/archive/<fecha>-<cambio>
Closes #<issue>
```

- **Tipos:** `feat`, `fix`, `docs`, `test`, `refactor`, `build`, `ci`, `chore`, `security`.
- **Alcance:** el módulo (`auth`, `plataforma`, `ventas`, `almacenes`…) o `openspec`, `repo`.
- **Un commit por cambio de OpenSpec**, con el código, las pruebas, las specs sincronizadas y el archivo del cambio juntos, para que la historia se lea cambio por cambio.

## Seguridad

- Los informes completos de auditoría quedan fuera del repositorio. El resumen y el estado de cada hallazgo van en [docs/seguridad/REGISTRO-AUDITORIA.md](docs/seguridad/REGISTRO-AUDITORIA.md).
- `THREAT-MODEL.md` es un borrador que revisa el dueño: no editarlo sin pedirlo.
- Nunca subir `.env`, claves ni credenciales. Las pruebas usan claves falsas.
