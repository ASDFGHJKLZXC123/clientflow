import '@testing-library/jest-dom/vitest';

// jsdom under Vitest does not always expose a fully featured Web Storage
// implementation, which can leave `localStorage` missing methods such as
// `clear()`. Install a small, standards-like polyfill so the Web Storage API
// behaves predictably in tests. This lives only in the test setup, so the real
// browser `localStorage` used at app runtime is left untouched.
class LocalStorageMock {
  private store = new Map<string, string>();

  get length(): number {
    return this.store.size;
  }

  clear(): void {
    this.store.clear();
  }

  getItem(key: string): string | null {
    return this.store.has(key) ? (this.store.get(key) as string) : null;
  }

  key(index: number): string | null {
    return Array.from(this.store.keys())[index] ?? null;
  }

  removeItem(key: string): void {
    this.store.delete(key);
  }

  setItem(key: string, value: string): void {
    this.store.set(String(key), String(value));
  }
}

Object.defineProperty(globalThis, 'localStorage', {
  configurable: true,
  writable: true,
  value: new LocalStorageMock() as unknown as Storage,
});
