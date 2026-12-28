"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Accessibility, LayoutGrid, Plus, Users } from "lucide-react";
import { api } from "@/lib/api";
import type { ResourceLayout } from "@/types/api";

/**
 * Seating layouts viewer and vendor manager (feature 3A.02).
 */
export function ResourceLayoutsPanel({
  resourceId,
  editable = false,
}: {
  resourceId: string;
  editable?: boolean;
}) {
  const qc = useQueryClient();
  const [name, setName] = useState("");
  const [style, setStyle] = useState("BANQUET");
  const [seated, setSeated] = useState("250");
  const [standing, setStanding] = useState("400");
  const [accessible, setAccessible] = useState(true);
  const [err, setErr] = useState<string | null>(null);

  const layoutsQ = useQuery({
    queryKey: ["resource-layouts", resourceId],
    enabled: Boolean(resourceId),
    queryFn: () => api.get<ResourceLayout[]>(`/availability/resources/${resourceId}/layouts`),
  });

  const addMut = useMutation({
    mutationFn: () =>
      api.post(`/vendor/availability/resources/${resourceId}/layouts`, {
        name,
        style,
        seatedCapacity: Math.max(0, Number(seated) || 0),
        standingCapacity: Math.max(0, Number(standing) || 0),
        accessible,
      }),
    onSuccess: () => {
      setName("");
      setErr(null);
      qc.invalidateQueries({ queryKey: ["resource-layouts", resourceId] });
    },
    onError: (e) => setErr(e instanceof Error ? e.message : "Could not add layout."),
  });

  const layouts = layoutsQ.data ?? [];

  return (
    <div className="space-y-3">
      <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-[#6f6876]">
        <LayoutGrid className="h-3.5 w-3.5 text-[#c25c16]" /> Seating Layouts
      </div>

      {layouts.length === 0 ? (
        <p className="text-xs text-[#6f6876]">No seating layouts published for this resource yet.</p>
      ) : (
        <div className="grid gap-2.5 sm:grid-cols-2">
          {layouts.map((l) => (
            <div key={l.id} className="rounded-xl border border-[#e6decb] bg-white p-3 text-xs">
              <div className="flex items-center justify-between gap-2">
                <span className="font-semibold text-[#141118]">{l.name}</span>
                <span className="rounded-md bg-[#f4efe6] px-1.5 py-0.5 text-[10px] font-semibold text-[#5a5361]">
                  {l.style}
                </span>
              </div>
              <div className="mt-2 flex flex-wrap items-center gap-3 text-[#5a5361]">
                <span className="inline-flex items-center gap-1">
                  <Users className="h-3.5 w-3.5 text-[#0d5a4b]" /> {l.seatedCapacity} seated / {l.standingCapacity} standing
                </span>
                {l.accessible && (
                  <span className="inline-flex items-center gap-1 text-[#0d5a4b]">
                    <Accessibility className="h-3.5 w-3.5" /> Accessible
                  </span>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {editable && (
        <div className="rounded-xl border border-dashed border-[#d2c5ae] bg-[#faf7f0] p-3">
          <p className="mb-2 inline-flex items-center gap-1 text-xs font-semibold text-[#141118]">
            <Plus className="h-3.5 w-3.5 text-[#c25c16]" /> Add Layout Configuration
          </p>
          {err && <p className="mb-2 text-xs text-rose-700">{err}</p>}
          <div className="grid gap-2 sm:grid-cols-2">
            <input value={name} onChange={(e) => setName(e.target.value)} placeholder="e.g. Royal Cluster" className="input-field py-1.5 text-xs" />
            <select value={style} onChange={(e) => setStyle(e.target.value)} className="input-field py-1.5 text-xs">
              <option value="BANQUET">Banquet</option>
              <option value="THEATRE">Theatre</option>
              <option value="CLUSTER">Cluster</option>
              <option value="U_SHAPE">U-Shape</option>
              <option value="CLASSROOM">Classroom</option>
            </select>
            <input type="number" min={0} value={seated} onChange={(e) => setSeated(e.target.value)} placeholder="Seated" className="input-field py-1.5 text-xs" />
            <input type="number" min={0} value={standing} onChange={(e) => setStanding(e.target.value)} placeholder="Standing" className="input-field py-1.5 text-xs" />
          </div>
          <div className="mt-2 flex flex-wrap items-center justify-between gap-2">
            <label className="inline-flex items-center gap-1.5 text-xs text-[#4c4552]">
              <input type="checkbox" checked={accessible} onChange={(e) => setAccessible(e.target.checked)} />
              Wheelchair accessible
            </label>
            <button
              type="button"
              disabled={!name.trim() || addMut.isPending}
              onClick={() => addMut.mutate()}
              className="btn-secondary px-3 py-1 text-xs"
            >
              {addMut.isPending ? "Adding…" : "Save Layout"}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
