"use client";

import { useEffect, useRef, useState } from "react";
import Hls from "hls.js";
import { userAPI } from "@/lib/api";

type Radio = { id: number; name: string };

export default function RadioPage() {
  const [radios, setRadios] = useState<Radio[]>([]);
  const [query, setQuery] = useState("");
  const [current, setCurrent] = useState<Radio | null>(null);
  const [url, setUrl] = useState("");
  const [msg, setMsg] = useState("Cargando…");
  const audio = useRef<HTMLAudioElement>(null);

  useEffect(() => {
    (async () => {
      const cats = (await userAPI.getCategories("live")).data.data || [];
      const cat = cats.find((c) => c.name === "Radio");
      const all: Radio[] = [];
      for (let page = 1, pages = 1; cat && page <= pages; page++) {
        const res = await userAPI.getChannels(page, 50, undefined, cat.id);
        all.push(...(res.data.data || []));
        pages = res.data.meta.pages;
      }
      setRadios(all);
      setMsg(all.length ? "Elige una radio" : "No hay radios cargadas");
    })().catch(() => setMsg("No se pudieron cargar las radios"));
  }, []);

  useEffect(() => {
    const el = audio.current;
    if (!el || !url) return;
    let hls: Hls | undefined;
    if (url.includes(".m3u8") && Hls.isSupported()) {
      hls = new Hls();
      hls.loadSource(url);
      hls.attachMedia(el);
    } else {
      el.src = url;
    }
    el.play().catch(() => setMsg("Pulsa play. Si no suena, la radio no responde."));
    return () => hls?.destroy();
  }, [url]);

  async function play(radio: Radio) {
    setCurrent(radio);
    setMsg(radio.name);
    try {
      const res = await userAPI.getChannel(radio.id);
      setUrl(res.data.data?.streams?.find((s) => s.is_active)?.url || "");
    } catch {
      setMsg("No se pudo abrir la radio");
    }
  }

  const shown = radios.filter((r) => r.name.toLowerCase().includes(query.toLowerCase()));

  return (
    <div className="max-w-2xl mx-auto p-4 space-y-3">
      <h1 className="text-2xl font-bold text-white">Radio</h1>
      <p className="text-sm text-dark-200">{msg}</p>
      <audio ref={audio} controls className="w-full" />
      <input
        className="w-full rounded-lg bg-dark-700 border border-dark-600 px-3 py-2 text-sm text-white"
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        placeholder="Buscar radio"
      />
      {shown.map((r) => (
        <button
          key={r.id}
          onClick={() => play(r)}
          className={`block w-full text-left py-2 border-b border-dark-700 ${current?.id === r.id ? "text-primary-500" : "text-white"}`}
        >
          {r.name}
        </button>
      ))}
    </div>
  );
}
