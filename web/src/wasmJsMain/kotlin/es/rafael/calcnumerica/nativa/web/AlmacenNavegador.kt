package es.rafael.calcnumerica.nativa.web

import kotlin.js.JsString
import kotlin.js.Promise

/*
 * El almacenamiento de la web en JavaScript: IndexedDB (base «calculadora-numerica», almacén «claves» de texto a texto, y «enlaces» para el
 * archivo de datos), con las escrituras agrupadas en una transacción por vuelta del bucle de eventos y vaciadas también al ocultar o cerrar
 * la página. Si una transacción falla (sin espacio…), lo apunta en `calcError` y vuelve a intentarlo con el siguiente cambio.
 */

internal fun jsIdbAbrir(): Promise<JsString?> = js(
    """new Promise((resolver) => {
        let hecho = false;
        const fin = (v) => { if (!hecho) { hecho = true; resolver(v); } };
        setTimeout(() => fin(null), 8000);
        try {
            const q = indexedDB.open('calculadora-numerica', 1);
            q.onupgradeneeded = () => { const db = q.result; db.createObjectStore('claves'); db.createObjectStore('enlaces'); };
            q.onerror = () => fin(null);
            q.onblocked = () => fin(null);
            q.onsuccess = () => {
                const db = q.result;
                globalThis.calcDb = db;
                globalThis.calcPendientes = new Map();
                globalThis.calcError = '';
                globalThis.calcVaciar = () => {
                    globalThis.calcProgramado = false;
                    const p = globalThis.calcPendientes;
                    if (!p.size) return;
                    const lote = new Map(p);
                    p.clear();
                    const devolver = (e) => {
                        globalThis.calcError = String((e && (e.name || e.message)) || e || 'error');
                        for (const [k, v] of lote) if (!p.has(k)) p.set(k, v);
                    };
                    try {
                        const t = db.transaction('claves', 'readwrite');
                        const st = t.objectStore('claves');
                        for (const [k, v] of lote) { if (v === null) st.delete(k); else st.put(v, k); }
                        t.oncomplete = () => { globalThis.calcError = ''; };
                        t.onerror = () => devolver(t.error);
                        t.onabort = () => devolver(t.error);
                    } catch (e) { devolver(e); }
                };
                addEventListener('pagehide', () => globalThis.calcVaciar());
                document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'hidden') globalThis.calcVaciar(); });
                try {
                    const todo = {};
                    const c = db.transaction('claves', 'readonly').objectStore('claves').openCursor();
                    c.onsuccess = () => { const k = c.result; if (k) { todo[k.key] = k.value; k.continue(); } else fin(JSON.stringify(todo)); };
                    c.onerror = () => fin(null);
                } catch (e) { fin(null); }
            };
        } catch (e) { fin(null); }
    })"""
)

/** Apunta un cambio ([v] null = borrar) para la próxima transacción. */
internal fun jsIdbPoner(k: String, v: String?): Unit = js(
    """(() => {
        globalThis.calcPendientes.set(k, v);
        if (!globalThis.calcProgramado) { globalThis.calcProgramado = true; setTimeout(() => globalThis.calcVaciar(), 0); }
    })()"""
)

internal fun jsIdbError(): String = js("globalThis.calcError || ''")
internal fun jsIdbPendientes(): Int = js("(globalThis.calcPendientes && globalThis.calcPendientes.size) || 0")

internal fun jsLsDisponible(): Boolean = js("(() => { try { localStorage.setItem('calculadora-prueba', '1'); localStorage.removeItem('calculadora-prueba'); return true; } catch (e) { return false; } })()")
internal fun jsLsLeer(k: String): String? = js("localStorage.getItem(k)")
internal fun jsLsEscribir(k: String, v: String): String = js("(() => { try { localStorage.setItem(k, v); return ''; } catch (e) { return String(e && e.name || e); } })()")
internal fun jsLsBorrar(k: String): Unit = js("(() => { try { localStorage.removeItem(k); } catch (e) {} })()")
internal fun jsLsClaves(): String = js("(() => { try { return JSON.stringify(Object.keys(localStorage)); } catch (e) { return '[]'; } })()")

/** Pide al navegador que no borre estos datos cuando le falte espacio (Chrome y Safari deciden solos; Firefox preguntaría: allí no se pide). */
internal fun jsPedirPersistencia(): Unit = js(
    """(() => { try { if (navigator.storage && navigator.storage.persist && !/Firefox\//.test(navigator.userAgent)) navigator.storage.persist().catch(() => {}); } catch (e) {} })()"""
)

/** Fecha y hora locales, cortas, de un instante en milisegundos. */
internal fun jsFechaHora(ms: Double): String = js("new Date(ms).toLocaleString('es-ES', { dateStyle: 'short', timeStyle: 'short' })")
