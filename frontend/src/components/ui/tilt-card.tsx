"use client";

import { useState, type MouseEvent, type ReactNode } from "react";

interface TiltCardProps {
  children: ReactNode;
  className?: string;
  maxDeg?: number;
  sheen?: boolean;
}

/**
 * Tactile 3D perspective card with subtle cursor-tracked tilt and specular sheen.
 * GPU-only transforms; automatically flattens under prefers-reduced-motion.
 */
export function TiltCard({
  children,
  className = "",
  maxDeg = 5,
  sheen = true,
}: TiltCardProps) {
  const [state, setState] = useState({ rx: 0, ry: 0, gx: 50, gy: 50, active: false });

  const onMove = (e: MouseEvent<HTMLDivElement>) => {
    const r = e.currentTarget.getBoundingClientRect();
    if (!r.width || !r.height) return;
    const x = (e.clientX - r.left) / r.width;
    const y = (e.clientY - r.top) / r.height;
    setState({
      rx: (0.5 - y) * maxDeg * 2,
      ry: (x - 0.5) * maxDeg * 2,
      gx: Math.round(x * 100),
      gy: Math.round(y * 100),
      active: true,
    });
  };

  const onLeave = () => {
    setState({ rx: 0, ry: 0, gx: 50, gy: 50, active: false });
  };

  return (
    <div className="stage-3d h-full">
      <div
        onMouseMove={onMove}
        onMouseLeave={onLeave}
        style={{
          transform: state.active
            ? `rotateX(${state.rx.toFixed(2)}deg) rotateY(${state.ry.toFixed(2)}deg) translateZ(6px)`
            : "rotateX(0deg) rotateY(0deg) translateZ(0px)",
        }}
        className={`card-3d relative h-full overflow-hidden ${className}`}
      >
        {sheen && (
          <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 z-10 transition-opacity duration-200"
            style={{
              opacity: state.active ? 1 : 0,
              background: `radial-gradient(320px circle at ${state.gx}% ${state.gy}%, rgba(255,255,255,0.22), transparent 65%)`,
            }}
          />
        )}
        {children}
      </div>
    </div>
  );
}
