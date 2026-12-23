import { useCallback, useEffect, useRef, useState } from 'react';
import { getLocalValue, setLocalValue } from './local-db';

export function useLocalState<T>(
  key: string,
  initial: T,
): [T, (next: T | ((current: T) => T)) => void, { ready: boolean; error: string | null }] {
  const [value, setValue] = useState<T>(initial);
  const valueRef = useRef<T>(initial);
  const [ready, setReady] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    getLocalValue<T>(key, initial)
      .then((stored) => {
        if (active) {
          valueRef.current = stored;
          setValue(stored);
          setReady(true);
          setError(null);
        }
      })
      .catch((reason: unknown) => {
        if (active) {
          setError(reason instanceof Error ? reason.message : 'Local database read failed');
          setReady(true);
        }
      });
    const onRemoteUpdate = (event: Event) => {
      const detail = (event as CustomEvent<{ key: string; payload: string }>).detail;
      if (!detail || detail.key !== key) return;
      try {
        const remote = JSON.parse(detail.payload) as T;
        valueRef.current = remote;
        setValue(remote);
        setError(null);
      } catch {
        setError('تعذر قراءة تحديث وصل من جهاز آخر');
      }
    };
    window.addEventListener('acc-local-state-updated', onRemoteUpdate);
    return () => {
      active = false;
      window.removeEventListener('acc-local-state-updated', onRemoteUpdate);
    };
  }, [key]);

  const update = useCallback((next: T | ((current: T) => T)) => {
    const resolved = typeof next === 'function'
      ? (next as (current: T) => T)(valueRef.current)
      : next;
    valueRef.current = resolved;
    setValue(resolved);
    void setLocalValue(key, resolved).then(() => setError(null)).catch((reason: unknown) => {
      setError(reason instanceof Error ? reason.message : 'Local database write failed');
    });
  }, [key]);

  return [value, update, { ready, error }];
}
