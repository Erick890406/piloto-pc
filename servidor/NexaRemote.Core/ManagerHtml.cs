namespace NexaRemote.Core;

/// <summary>
/// Manager local (solo 127.0.0.1): página propia negro profundo + ámbar #FFB224.
/// Iconos vectoriales propios de trazo grueso (2.8 sobre viewBox 24), centrados
/// por construcción con flex. Español cubano con tú.
/// </summary>
public static class ManagerHtml
{
    public static string Pagina => """
    <!DOCTYPE html>
    <html lang="es">
    <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <link rel="icon" href="data:image/svg+xml,%3Csvg xmlns=%27http://www.w3.org/2000/svg%27 viewBox=%270 0 108 108%27%3E%3Crect width=%27108%27 height=%27108%27 rx=%2724%27 fill=%27%230B0D10%27/%3E%3Ccircle cx=%2754%27 cy=%2754%27 r=%2732%27 fill=%27none%27 stroke=%27%23FFB224%27 stroke-width=%277%27/%3E%3Ccircle cx=%2754%27 cy=%2754%27 r=%279%27 fill=%27%23FFB224%27/%3E%3C/svg%3E"><title>Piloto-PC — Manager</title>
    <style>
      :root{--abismo:#0B0D10;--camara:#12151A;--membrana:#1A1E25;--ambar:#FFB224;--brillo:#FFCF5C;--hueso:#ECE9E2;--humo:#9AA3AD}
      *{box-sizing:border-box}
      body{margin:0;background:var(--abismo);color:var(--hueso);font-family:"Segoe UI",system-ui,sans-serif;padding:28px 18px 48px}
      main{max-width:860px;margin:0 auto;display:flex;flex-direction:column;gap:18px}
      header{display:flex;align-items:center;gap:16px}
      .logo{width:56px;height:56px;border-radius:16px;background:var(--camara);border:1px solid var(--membrana);
            display:flex;align-items:center;justify-content:center;flex:none}
      .logo svg{width:34px;height:34px;display:block}
      h1{font-size:26px;margin:0;letter-spacing:.2px}
      h1 span{color:var(--ambar)}
      .sub{color:var(--humo);margin:2px 0 0;font-size:14px}
      section{background:var(--camara);border:1px solid var(--membrana);border-radius:20px;padding:20px 22px;
              box-shadow:0 14px 34px rgba(0,0,0,.45)}
      h2{margin:0 0 6px;font-size:17px;display:flex;align-items:center;gap:10px}
      h2 .ico{width:30px;height:30px;border-radius:9px;background:var(--membrana);
              display:flex;align-items:center;justify-content:center;flex:none}
      h2 .ico svg{width:18px;height:18px;display:block}
      p{color:var(--humo);font-size:14px;line-height:1.5;margin:6px 0 12px}
      .codigo{font-size:52px;font-weight:700;letter-spacing:14px;color:var(--ambar);text-align:center;
              padding:14px 0 6px;font-variant-numeric:tabular-nums;text-shadow:0 0 26px rgba(255,178,36,.35)}
      .centrado{text-align:center}
      button{background:var(--ambar);color:#1A1206;border:0;border-radius:12px;padding:11px 18px;
             font-size:14px;font-weight:700;cursor:pointer;display:inline-flex;align-items:center;justify-content:center;gap:8px}
      button:hover{background:var(--brillo)}
      button.secundario{background:var(--membrana);color:var(--hueso);border:1px solid #2A303B}
      button.peligro{background:transparent;color:#FF7A6B;border:1px solid #5A2B26;padding:7px 12px;font-size:13px}
      button svg{width:17px;height:17px;display:block;flex:none}
      label{display:flex;align-items:flex-start;gap:10px;font-size:14px;margin:14px 0 4px;cursor:pointer}
      label input[type=checkbox]{width:19px;height:19px;accent-color:var(--ambar);margin-top:1px;flex:none}
      label small{display:block;color:var(--humo);font-size:12.5px;margin-top:2px;line-height:1.45}
      textarea,input[type=password],input[type=text]{width:100%;background:var(--abismo);color:var(--hueso);
        border:1px solid var(--membrana);border-radius:12px;padding:11px 13px;font-size:14px;margin-top:8px;font-family:inherit}
      textarea{min-height:74px;resize:vertical}
      .fila{display:flex;align-items:center;justify-content:space-between;gap:14px;padding:11px 0;border-top:1px solid var(--membrana)}
      .fila:first-of-type{border-top:0}
      .fila b{font-size:14.5px}
      .fila small{display:block;color:var(--humo);font-size:12.5px;margin-top:2px}
      pre{background:var(--abismo);border:1px solid var(--membrana);border-radius:12px;padding:13px 15px;
          font-size:12.5px;line-height:1.55;color:var(--humo);max-height:240px;overflow:auto;white-space:pre-wrap;margin:10px 0 0}
      .aviso{color:var(--ambar);font-size:13.5px;min-height:19px;margin-top:10px}
      code{color:var(--brillo);font-size:12.5px;word-break:break-all}
    </style>
    </head>
    <body>
    <main>
      <header>
        <div class="logo" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="#FFB224" stroke-width="2.8" stroke-linecap="round">
            <circle cx="12" cy="12" r="8.2"/><circle cx="12" cy="12" r="2.6" fill="#FFB224" stroke="none"/>
          </svg>
        </div>
        <div>
          <h1>Piloto<span>-PC</span></h1>
          <p class="sub" id="subtitulo">Manager local de tu PC</p>
        </div>
      </header>

      <section>
        <h2><span class="ico"><svg viewBox="0 0 24 24" fill="none" stroke="#FFB224" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="8" cy="15" r="4.6"/><path d="M11.4 11.6 20 3"/><path d="M16.4 6.6l3 3"/></svg></span>Empareja tu teléfono</h2>
        <p>Abre Piloto-PC en tu teléfono, elige esta PC y escribe este código. Caduca en 5 minutos y sirve una sola vez.</p>
        <div class="codigo" id="codigo">------</div>
        <p class="centrado" id="caduca"></p>
        <div class="centrado">
          <button id="btn-codigo" type="button">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round"><path d="M20 12a8 8 0 1 1-2.3-5.6"/><path d="M20 3v4.4h-4.4"/></svg>
            Código nuevo
          </button>
        </div>
        <p>Huella del certificado (tu teléfono la fija al emparejar):<br><code id="huella"></code></p>
      </section>

      <section>
        <h2><span class="ico"><svg viewBox="0 0 24 24" fill="none" stroke="#FFB224" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round"><rect x="7" y="2.8" width="10" height="18.4" rx="2.6"/><path d="M10.8 18.4h2.4"/></svg></span>Tus dispositivos</h2>
        <p>Estos teléfonos ya están emparejados. Si pierdes uno, revócalo aquí y deja de entrar al momento.</p>
        <div id="dispositivos"></div>
      </section>

      <section>
        <h2><span class="ico"><svg viewBox="0 0 24 24" fill="none" stroke="#FFB224" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="3.2"/><path d="M12 2.8v3M12 18.2v3M2.8 12h3M18.2 12h3M5.5 5.5l2.1 2.1M16.4 16.4l2.1 2.1M18.5 5.5l-2.1 2.1M7.6 16.4l-2.1 2.1"/></svg></span>Ajustes</h2>
        <label><input type="checkbox" id="aj-archivos"><span>Compartir archivos
          <small>Apagado por defecto. Si lo activas, tu teléfono solo ve las carpetas que pongas abajo, nada más.</small></span></label>
        <textarea id="aj-raices" placeholder="Una carpeta por línea, por ejemplo:&#10;C:\Users\TuUsuario\Descargas"></textarea>
        <label><input type="checkbox" id="aj-comando"><span>Permitir ejecutar comandos
          <small>Apagado por defecto. Solo actívalo si sabes lo que haces: un teléfono emparejado podría correr comandos en tu PC.</small></span></label>
        <label><input type="checkbox" id="aj-arranque"><span>Arrancar con tu sesión de Windows
          <small>Piloto-PC se abre solo en la bandeja cuando entras a tu cuenta.</small></span></label>
        <label style="cursor:default"><span style="flex:1">Contraseña de emparejamiento (opcional)
          <small id="aj-pass-estado">Sin contraseña: basta el código de 6 dígitos.</small>
          <input type="password" id="aj-pass" placeholder="Escribe una contraseña nueva para ponerla o cambiarla" autocomplete="new-password">
          </span></label>
        <label><input type="checkbox" id="aj-pass-quitar"><span>Quitar la contraseña</span></label>
        <div style="margin-top:16px">
          <button id="btn-guardar" type="button">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4.5 12.6 9.6 17.7 19.5 6.8"/></svg>
            Guardar ajustes
          </button>
          <div class="aviso" id="aviso"></div>
        </div>
      </section>

      <section>
        <h2><span class="ico"><svg viewBox="0 0 24 24" fill="none" stroke="#FFB224" stroke-width="2.8" stroke-linecap="round"><path d="M4 6.5h16M4 12h16M4 17.5h10"/></svg></span>Registro</h2>
        <p>Conexiones y acciones sensibles recientes en tu PC.</p>
        <pre id="registro">Cargando…</pre>
      </section>
    </main>
    <script>
      const $ = id => document.getElementById(id);
      async function api(ruta, cuerpo){
        const r = await fetch(ruta, cuerpo ? {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify(cuerpo)} : undefined);
        return r.json();
      }
      function pintar(e){
        $('subtitulo').textContent = 'Manager local · ' + e.server + ' · versión ' + e.version;
        $('codigo').textContent = e.code;
        $('caduca').textContent = 'Caduca en ' + Math.max(0, Math.round(e.codeExpiresInSec/60*10)/10) + ' min · puertos: control ' + e.ports.control + ' · web ' + e.ports.web;
        $('huella').textContent = e.fingerprint;
        const caja = $('dispositivos');
        caja.innerHTML = '';
        if(!e.devices.length){ caja.innerHTML = '<p>Todavía no tienes ningún teléfono emparejado.</p>'; }
        for(const d of e.devices){
          const fila = document.createElement('div'); fila.className = 'fila';
          const info = document.createElement('div');
          const b = document.createElement('b'); b.textContent = d.name || 'Teléfono';
          const s = document.createElement('small');
          s.textContent = 'Emparejado el ' + new Date(d.created).toLocaleString() + ' · último uso ' + new Date(d.lastUse).toLocaleString();
          info.append(b, s);
          const btn = document.createElement('button'); btn.className = 'peligro'; btn.type = 'button'; btn.textContent = 'Revocar';
          btn.onclick = async () => { pintar(await api('/api/revocar', {id:d.id})); };
          fila.append(info, btn); caja.append(fila);
        }
        $('aj-archivos').checked = e.settings.filesEnabled;
        $('aj-raices').value = (e.settings.roots || []).join('\n');
        $('aj-comando').checked = e.settings.commandEnabled;
        $('aj-arranque').checked = e.settings.startWithSession;
        $('aj-pass-estado').textContent = e.settings.hasPassword
          ? 'Hay contraseña puesta: al emparejar se pide además del código.'
          : 'Sin contraseña: basta el código de 6 dígitos.';
        $('registro').textContent = (e.log || []).join('\n') || 'Sin actividad todavía.';
      }
      async function cargar(){ try{ pintar(await api('/api/estado')); }catch(_){} }
      $('btn-codigo').onclick = async () => pintar(await api('/api/codigo', {}));
      $('btn-guardar').onclick = async () => {
        const cuerpo = {
          filesEnabled: $('aj-archivos').checked,
          roots: $('aj-raices').value.split('\n').map(s => s.trim()).filter(Boolean),
          commandEnabled: $('aj-comando').checked,
          startWithSession: $('aj-arranque').checked,
          password: $('aj-pass').value,
          clearPassword: $('aj-pass-quitar').checked
        };
        pintar(await api('/api/ajustes', cuerpo));
        $('aj-pass').value = ''; $('aj-pass-quitar').checked = false;
        $('aviso').textContent = 'Ajustes guardados.';
        setTimeout(() => $('aviso').textContent = '', 3500);
      };
      cargar();
      setInterval(cargar, 15000);
    </script>
    </body>
    </html>
    """;

    /// <summary>Página mínima del cliente web cuando ../web todavía no existe.</summary>
    public static string PaginaWebMinima => """
    <!DOCTYPE html>
    <html lang="es"><head><meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <link rel="icon" href="data:image/svg+xml,%3Csvg xmlns=%27http://www.w3.org/2000/svg%27 viewBox=%270 0 108 108%27%3E%3Crect width=%27108%27 height=%27108%27 rx=%2724%27 fill=%27%230B0D10%27/%3E%3Ccircle cx=%2754%27 cy=%2754%27 r=%2732%27 fill=%27none%27 stroke=%27%23FFB224%27 stroke-width=%277%27/%3E%3Ccircle cx=%2754%27 cy=%2754%27 r=%279%27 fill=%27%23FFB224%27/%3E%3C/svg%3E"><title>Piloto-PC</title>
    <style>
      body{margin:0;min-height:100vh;background:#0B0D10;color:#ECE9E2;display:flex;align-items:center;justify-content:center;
           font-family:"Segoe UI",system-ui,sans-serif;padding:24px;box-sizing:border-box}
      .tarjeta{max-width:440px;background:#12151A;border:1px solid #1A1E25;border-radius:20px;padding:30px;text-align:center}
      .logo{width:64px;height:64px;margin:0 auto 16px;border-radius:18px;background:#1A1E25;display:flex;align-items:center;justify-content:center}
      .logo svg{width:38px;height:38px;display:block}
      h1{margin:0 0 8px;font-size:24px} h1 span{color:#FFB224}
      p{color:#9AA3AD;line-height:1.55;font-size:15px;margin:0}
    </style></head><body>
    <div class="tarjeta">
      <div class="logo"><svg viewBox="0 0 24 24" fill="none" stroke="#FFB224" stroke-width="2.8" stroke-linecap="round">
        <circle cx="12" cy="12" r="8.2"/><circle cx="12" cy="12" r="2.6" fill="#FFB224" stroke="none"/></svg></div>
      <h1>Piloto<span>-PC</span></h1>
      <p>El servidor está encendido, pero el cliente web todavía no está en esta copia.
         Usa la app de Android para controlar tu PC, o coloca la carpeta <b>web</b> junto al servidor y recarga.</p>
    </div></body></html>
    """;
}
