import { DestroyRef, Signal, effect, inject, untracked } from '@angular/core';

/** Runs a task now and then every few seconds, until the component that asked is destroyed. */
export function poll(milliseconds: number, task: () => Promise<unknown>): void {
  const run = () => { task().catch(() => { /* the next round retries */ }); };
  run();
  const id = setInterval(run, milliseconds);
  inject(DestroyRef).onDestroy(() => clearInterval(id));
}

/** Like poll, and also runs at once whenever the watched value changes. */
export function pollAndWatch(milliseconds: number, watched: Signal<unknown>, task: () => Promise<unknown>): void {
  const run = () => { task().catch(() => { /* the next round retries */ }); };
  effect(() => {
    watched();
    untracked(run);
  });
  const id = setInterval(run, milliseconds);
  inject(DestroyRef).onDestroy(() => clearInterval(id));
}
