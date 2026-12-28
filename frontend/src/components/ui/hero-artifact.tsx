"use client";

import { useState, type MouseEvent } from "react";
import { CalendarCheck2, CheckCircle2, FileText, Lock, ShieldCheck } from "lucide-react";

/**
 * Interactive 3D floating architectural artifact stack illustrating the real
 * DIGIUTSAV reservation workflow: exclusion-locked slots, versioned itemized quotes,
 * and append-only audit timeline. Contains ZERO fabricated venue names or prices.
 */
export function HeroArtifact() {
  const [tilt, setTilt] = useState({ rx: 4, ry: -8 });

  const onMove = (e: MouseEvent<HTMLDivElement>) => {
    const r = e.currentTarget.getBoundingClientRect();
    const x = (e.clientX - r.left) / r.width;
    const y = (e.clientY - r.top) / r.height;
    setTilt({ rx: (0.5 - y) * 14, ry: (x - 0.5) * 16 - 4 });
  };

  const onLeave = () => setTilt({ rx: 4, ry: -8 });

  return (
    <div
      onMouseMove={onMove}
      onMouseLeave={onLeave}
      className="stage-3d relative mx-auto hidden w-full max-w-[430px] select-none py-6 lg:block"
      aria-hidden="true"
    >
      {/* Ambient glow behind the 3D stack */}
      <div className="animate-orb pointer-events-none absolute -inset-6 rounded-full bg-[radial-gradient(circle_at_45%_45%,rgba(224,123,44,0.34),rgba(13,90,75,0.2)_52%,transparent_75%)] blur-2xl" />

      <div
        style={{
          transform: `rotateX(${tilt.rx.toFixed(1)}deg) rotateY(${tilt.ry.toFixed(1)}deg)`,
          transformStyle: "preserve-3d",
          transition: "transform 260ms cubic-bezier(0.2, 0.8, 0.2, 1)",
        }}
        className="relative"
      >
        {/* Back depth plate: Workflow timeline */}
        <div
          style={{ transform: "translateZ(-34px) translateX(28px) translateY(-18px)" }}
          className="glass-dark absolute inset-x-4 top-0 rounded-2xl p-4 opacity-75"
        >
          <div className="flex items-center justify-between text-[11px] font-semibold text-[#d4cbbd]">
            <span>Reservation State Machine</span>
            <span className="font-mono text-emerald-300">APPEND-ONLY</span>
          </div>
          <div className="mt-3 flex items-center gap-2 text-[10px] text-[#e9e1d5]">
            {["Enquiry", "Quote", "Hold", "Confirm"].map((step, i) => (
              <div key={step} className="flex items-center gap-1.5">
                <span className="rounded-md bg-white/10 px-2 py-1 font-semibold">{step}</span>
                {i < 3 && <span className="text-[#e07b2c]">→</span>}
              </div>
            ))}
          </div>
        </div>

        {/* Main elevated card: Live Exclusion-Locked Resource */}
        <div
          style={{ transform: "translateZ(20px)" }}
          className="glass-dark relative mt-14 rounded-2xl p-5"
        >
          <div className="flex items-center justify-between">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-500/15 px-2.5 py-1 text-[11px] font-semibold text-emerald-300">
              <Lock className="h-3 w-3" /> Exclusion-Locked Ledger
            </span>
            <span className="font-mono text-[10px] text-[#b8afa2]">PostgreSQL 18</span>
          </div>

          <h3 className="font-display mt-4 text-xl font-semibold text-white">
            Resource-Level Slot Control
          </h3>
          <p className="mt-1 text-xs leading-relaxed text-[#cfc6ba]">
            Halls, partitions, nightly room pools &amp; turnaround buffers synchronized online and offline in one transaction.
          </p>

          {/* Architectural mini calendar matrix (illustrative slot states, no fake dates) */}
          <div className="mt-4 grid grid-cols-7 gap-1.5 text-center text-[10px]">
            {["M", "T", "W", "T", "F", "S", "S"].map((d, i) => (
              <span key={i} className="text-[#8e8596]">{d}</span>
            ))}
            {[
              "open", "open", "held", "open", "open", "lock", "open",
              "open", "lock", "open", "open", "held", "open", "open",
            ].map((st, idx) => (
              <span
                key={idx}
                className={`flex h-7 items-center justify-center rounded-md border font-mono text-[9px] font-semibold ${
                  st === "lock"
                    ? "border-emerald-400/35 bg-emerald-500/20 text-emerald-200"
                    : st === "held"
                    ? "border-amber-400/35 bg-amber-500/20 text-amber-200"
                    : "border-white/10 bg-white/[0.04] text-[#9e95a6]"
                }`}
              >
                {st === "lock" ? "CNF" : st === "held" ? "HLD" : "—"}
              </span>
            ))}
          </div>

          <div className="mt-4 flex items-center justify-between border-t border-white/10 pt-3 text-[11px] text-[#dcd4c9]">
            <span className="inline-flex items-center gap-1.5">
              <CheckCircle2 className="h-3.5 w-3.5 text-emerald-400" />
              20-thread race verified: 1 win / 19 blocked
            </span>
          </div>
        </div>

        {/* Floating bottom-left artifact: Itemized Quote 6A.03 */}
        <div
          style={{ transform: "translateZ(56px) translateX(-22px) translateY(-12px)" }}
          className="animate-float-reverse glass-light relative mt-2 w-72 rounded-2xl p-4 text-[#141118]"
        >
          <div className="flex items-center justify-between">
            <span className="inline-flex items-center gap-1.5 text-[11px] font-bold text-[#c25c16]">
              <FileText className="h-3.5 w-3.5" /> Itemized Quote · 6A.03
            </span>
            <span className="rounded bg-[#f4efe6] px-1.5 py-0.5 font-mono text-[9px] font-bold text-[#5a5361]">
              VERSIONED
            </span>
          </div>
          <div className="mt-2.5 space-y-1.5 text-[11px]">
            <div className="flex justify-between text-[#4c4552]">
              <span>Hall rent &amp; room nights</span>
              <span className="font-mono font-semibold text-[#141118]">qty × nights</span>
            </div>
            <div className="flex justify-between text-[#4c4552]">
              <span>Variable / unknown charges</span>
              <span className="rounded bg-amber-100 px-1.5 py-0.5 text-[10px] font-semibold text-amber-800">TBD</span>
            </div>
            <div className="flex justify-between border-t border-[#e6decb] pt-1.5 font-semibold text-[#0d5a4b]">
              <span className="inline-flex items-center gap-1">
                <ShieldCheck className="h-3.5 w-3.5" /> Online checkout
              </span>
              <span>None in Rel. 2</span>
            </div>
          </div>
        </div>

        {/* Floating top-right chip */}
        <div
          style={{ transform: "translateZ(68px)" }}
          className="glass-light absolute -right-4 top-20 flex items-center gap-2 rounded-full px-3.5 py-2 text-[11px] font-semibold text-[#141118]"
        >
          <CalendarCheck2 className="h-3.5 w-3.5 text-[#0d5a4b]" />
          <span>Real-time PG18 sync</span>
        </div>
      </div>
    </div>
  );
}
