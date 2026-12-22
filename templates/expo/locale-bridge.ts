/** Framework-independent React Native/Expo adapter. A caller-owned native module wraps YLocaleStateBridge.
 * This does not introduce a second language store or overwrite an app's business translations. */
export type LocaleState = { local: string; effective: string; localeTag: string };
export interface NativeLocale {
  getState(): Promise<LocaleState>;
  setChoice(choice: string): Promise<void>;
  subscribe(listener: (state: LocaleState) => void): { remove(): void };
}
export function connectLocale(native: NativeLocale, apply: (state: LocaleState) => void) {
  let closed = false;
  let revision = 0;
  const subscription = native.subscribe(state => {
    revision++;
    if (!closed) apply(state);
  });
  const initial = revision;
  const ready = native.getState().then(state => {
    if (!closed && initial === revision) apply(state);
  });
  return {
    ready,
    setChoice: (choice: string) => native.setChoice(choice),
    close() { if (!closed) { closed = true; subscription.remove(); } },
  };
}
