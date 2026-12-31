import { Injectable, signal } from '@angular/core';

export interface Question { title: string; text: string; yes: string; no: string; answer: (ok: boolean) => void; }

/** A yes/no window inside the app. Some browsers block the built-in pop-up. */
@Injectable({ providedIn: 'root' })
export class Confirm {
  private readonly current = signal<Question | null>(null);
  readonly question = this.current.asReadonly();

  ask(title: string, text: string, yes: string, no = 'Back'): Promise<boolean> {
    this.current()?.answer(false);
    return new Promise(resolve => this.current.set({
      title, text, yes, no,
      answer: ok => {
        this.current.set(null);
        resolve(ok);
      }
    }));
  }
}
