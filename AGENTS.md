# Piloto-PC — instrucciones para agentes de IA

Si tu usuario te pide instalar, actualizar, verificar o desinstalar
Piloto-PC, sigue **[INSTALACION-AGENTES.md](INSTALACION-AGENTES.md)**:
comandos exactos, no interactivos, con `--json` y códigos de salida claros.

Resumen mínimo:

```powershell
# Instalar en un paso (descarga, verifica SHA-256, instala, enciende)
irm https://raw.githubusercontent.com/Erick890406/piloto-pc/main/instalar.ps1 | iex

# Verificar (éxito = salida 0, instalado y encendido en true)
& "$env:LOCALAPPDATA\Programs\PilotoPC\PilotoPC.exe" --estado --json

# Código para que la persona empareje su teléfono
& "$env:LOCALAPPDATA\Programs\PilotoPC\PilotoPC.exe" --codigo-emparejamiento --json

# Desinstalar (conserva datos; --borrar-datos solo si la persona lo pide)
& "$env:LOCALAPPDATA\Programs\PilotoPC\PilotoPC.exe" --desinstalar --silencioso --json
```

Reglas:

- Verifica el SHA-256 contra `SHA256SUMS.txt` antes de ejecutar descargas.
- El único paso con administrador es el cortafuegos
  (`--cortafuegos-local`, salida 3 si falta): pide permiso a la persona.
- Cortafuegos **solo red local**; nunca expongas 19512/19513 a internet
  ni reenvíes puertos en el router.
- El código de emparejamiento es para la persona: no lo publiques.
- No actives archivos ni comandos (apagados por defecto) sin petición
  expresa de la persona.
- Para compilar desde el código: `servidor/probar.sh`,
  `servidor/publicar.sh`, `android/build-apk.sh`, `android/test/run-test.sh`.
  Empaquetar una Release: `scripts/empaquetar-release.sh`.
