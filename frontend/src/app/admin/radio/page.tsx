"use client";

import { useCallback, useEffect, useState, type FormEvent } from "react";
import { adminAPI, userAPI } from "@/lib/api";

type Radio = { id: number; name: string };

const input = "w-full rounded-lg bg-dark-700 border border-dark-600 px-3 py-2 text-sm text-white";
const button = "rounded-lg bg-primary-500 px-4 py-2 text-sm text-white disabled:opacity-50";

async function radioCategory(): Promise<number> {
  const list = (await adminAPI.getCategoriesByType("live")).data.data || [];
  const found = list.find((c) => c.name === "Radio");
  if (found) return found.id;
  const created = await adminAPI.createCategory({ name: "Radio", slug: "radio", type: "live" });
  return created.data.data!.id;
}

export default function AdminRadioPage() {
  const [radios, setRadios] = useState<Radio[]>([]);
  const [m3u, setM3u] = useState("");
  const [name, setName] = useState("");
  const [url, setUrl] = useState("");
  const [msg, setMsg] = useState("");
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    const id = await radioCategory();
    const all: Radio[] = [];
    let page = 1;
    let pages = 1;
    do {
      const res = await userAPI.getChannels(page, 50, undefined, id);
      all.push(...(res.data.data || []));
      pages = res.data.meta.pages;
      page++;
    } while (page <= pages);
    setRadios(all);
  }, []);

  useEffect(() => {
    load().catch(() => setMsg("No se pudieron cargar las radios"));
  }, [load]);

  async function run(task: () => Promise<void>) {
    setBusy(true);
    try {
      await task();
      await load();
    } catch {
      setMsg("Ocurrió un error. Revisa el enlace e inténtalo otra vez.");
    } finally {
      setBusy(false);
    }
  }

  function importList(e: FormEvent) {
    e.preventDefault();
    run(async () => {
      await adminAPI.iptvImport({ m3u_url: m3u.trim(), source: "radio", replace: false });
      setMsg("Importando…");
      for (;;) {
        await new Promise((r) => setTimeout(r, 2000));
        const s = (await adminAPI.iptvStatus()).data.data!;
        setMsg(s.error || s.message);
        if (!s.running) break;
      }
      setM3u("");
    });
  }

  function addRadio(e: FormEvent) {
    e.preventDefault();
    run(async () => {
      const category = await radioCategory();
      const res = await adminAPI.createChannel({ name: name.trim(), category_id: category, is_active: true });
      const link = url.trim();
      await adminAPI.addStream(res.data.data!.id, {
        url: link,
        stream_format: link.includes(".m3u8") ? "hls" : "mpegts",
        is_active: true,
      });
      setName("");
      setUrl("");
      setMsg("Radio agregada");
    });
  }

  function edit(radio: Radio) {
    const newName = window.prompt("Nombre", radio.name)?.trim();
    if (!newName) return;
    const link = window.prompt("Nuevo enlace (vacío = no cambiar)", "")?.trim();
    run(async () => {
      await adminAPI.updateChannel(radio.id, { name: newName });
      if (link) {
        const stream = (await adminAPI.getChannel(radio.id)).data.data?.streams?.[0];
        const data = { url: link, stream_format: link.includes(".m3u8") ? ("hls" as const) : ("mpegts" as const), is_active: true };
        if (stream) await adminAPI.updateStream(radio.id, stream.id, data);
        else await adminAPI.addStream(radio.id, data);
      }
      setMsg("Radio actualizada");
    });
  }

  function remove(radio: Radio) {
    if (!window.confirm(`¿Borrar ${radio.name}?`)) return;
    run(async () => {
      await adminAPI.deleteChannel(radio.id);
      setMsg("Radio borrada");
    });
  }

  return (
    <div className="space-y-6 max-w-2xl">
      <h1 className="text-2xl font-bold text-white">Radio</h1>
      {msg && <p className="text-sm text-dark-200">{msg}</p>}

      <form onSubmit={importList} className="space-y-2">
        <h2 className="font-medium text-white">Cargar lista M3U</h2>
        <input className={input} type="url" required value={m3u} onChange={(e) => setM3u(e.target.value)} placeholder="https://…/radios.m3u" />
        <button className={button} disabled={busy}>Importar</button>
      </form>

      <form onSubmit={addRadio} className="space-y-2">
        <h2 className="font-medium text-white">Agregar una radio</h2>
        <input className={input} required value={name} onChange={(e) => setName(e.target.value)} placeholder="Nombre" />
        <input className={input} type="url" required value={url} onChange={(e) => setUrl(e.target.value)} placeholder="Enlace de audio" />
        <button className={button} disabled={busy}>Agregar</button>
      </form>

      <div className="space-y-2">
        <h2 className="font-medium text-white">Radios ({radios.length})</h2>
        {radios.map((r) => (
          <div key={r.id} className="flex items-center justify-between border-b border-dark-700 py-2">
            <span className="text-sm text-white">{r.name}</span>
            <button className="ml-auto mr-4 text-sm text-primary-500" disabled={busy} onClick={() => edit(r)}>Editar</button>
            <button className="text-sm text-red-400" disabled={busy} onClick={() => remove(r)}>Borrar</button>
          </div>
        ))}
      </div>
    </div>
  );
}
