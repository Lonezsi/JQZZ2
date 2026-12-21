import { useCallback, useEffect, useState } from "react";

/**
 * Two-press confirm: the first press() arms and returns false, a second one
 * while armed returns true. Disarms by itself after `ms`; call disarm on blur.
 */
export function useArmed(ms = 4000) {
  const [armed, setArmed] = useState(false);
  useEffect(() => {
    if (!armed) return;
    const t = window.setTimeout(() => setArmed(false), ms);
    return () => window.clearTimeout(t);
  }, [armed, ms]);
  const press = useCallback(() => {
    if (armed) {
      setArmed(false);
      return true;
    }
    setArmed(true);
    return false;
  }, [armed]);
  const disarm = useCallback(() => setArmed(false), []);
  return { armed, press, disarm };
}
