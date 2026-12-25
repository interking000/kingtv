"use client";

import { AlertTriangle } from "lucide-react";

export default function AdminError({
  error,
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  return (
    <div className="flex flex-col items-center justify-center py-20 px-4">
      <AlertTriangle size={48} className="text-red-400 mb-4" />
      <h2 className="text-xl font-semibold text-dark-100 mb-2">Error en el panel</h2>
      <p className="text-dark-400 mb-4 text-center max-w-md">
        Ocurrio un error inesperado. Intenta recargar la seccion.
      </p>
      <pre className="mb-6 max-w-full overflow-x-auto rounded-lg bg-dark-900 border border-dark-700 p-3 text-xs text-red-300 whitespace-pre-wrap break-all">
        {error?.message || "Sin detalle"}
        {error?.digest ? `\nDigest: ${error.digest}` : ""}
      </pre>
      <button
        onClick={reset}
        className="px-6 py-2 bg-primary-600 text-white rounded-lg hover:bg-primary-700 transition-colors"
      >
        Reintentar
      </button>
    </div>
  );
}
