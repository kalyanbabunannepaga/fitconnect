import { Injectable, signal } from '@angular/core';

export interface Due {
  amount: number;
  what: string;
  /** Asks the server to approve and confirm. Returns the payment reference. */
  charge: () => Promise<string>;
  finish: (paid: boolean) => void;
}

/** Opens the demo payment window. No card or bank details are taken and no money moves. */
@Injectable({ providedIn: 'root' })
export class Checkout {
  private readonly current = signal<Due | null>(null);
  readonly due = this.current.asReadonly();

  pay(amount: number, what: string, charge: () => Promise<string>): Promise<void> {
    this.current()?.finish(false);
    return new Promise((resolve, reject) => this.current.set({
      amount, what, charge,
      finish: paid => {
        this.current.set(null);
        if (paid) resolve();
        else reject(new Error('Payment cancelled.'));
      }
    }));
  }
}
