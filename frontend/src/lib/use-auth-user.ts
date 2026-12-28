"use client";

import { useEffect, useState } from "react";
import { getStoredUser } from "@/lib/api";
import type { UserProfile } from "@/types/api";

/**
 * Hydration-safe auth state hook. Avoids reading localStorage during SSR/initial render.
 */
export function useAuthUser(): { user: UserProfile | null; ready: boolean } {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    const sync = () => {
      setUser(getStoredUser());
      setReady(true);
    };
    sync();
    window.addEventListener("auth-changed", sync);
    window.addEventListener("storage", sync);
    return () => {
      window.removeEventListener("auth-changed", sync);
      window.removeEventListener("storage", sync);
    };
  }, []);

  return { user, ready };
}
