import {useMemo, useState} from 'react';

// Readers are keyed by book id. Only touched fields shadow later changes to defaults.
export function useBookSettings<T extends object>(id: string, defaults: T) {
  const key = `docbox:layout:${id}`;
  const [overrides, set] = useState<Partial<T>>(() => {
    try {
      return JSON.parse(localStorage.getItem(key) || '{}') ?? {};
    } catch {
      return {};
    }
  });
  const settings = useMemo(
    () => ({...defaults, ...overrides}),
    [defaults, overrides],
  );
  function update(change?: Partial<T>) {
    const next = change ? {...overrides, ...change} : {};
    set(next);
    try {
      if (change) localStorage.setItem(key, JSON.stringify(next));
      else localStorage.removeItem(key);
    } catch {
      /* The current session still works without storage. */
    }
  }
  return {settings, update, custom: Object.keys(overrides).length > 0};
}
