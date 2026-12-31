import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { Checkout, Due } from '../../core/checkout';
import { errorMessage } from '../../core/errors';

type Step = 'choose' | 'processing' | 'paid' | 'failed';

@Component({
  selector: 'app-checkout-dialog',
  templateUrl: './checkout-dialog.html',
  styleUrl: './checkout-dialog.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class CheckoutDialog {
  protected readonly checkout = inject(Checkout);
  protected readonly methods = ['Card', 'UPI', 'Net banking'];
  protected readonly method = signal('Card');
  protected readonly step = signal<Step>('choose');
  protected readonly reference = signal('');
  protected readonly problem = signal('');

  constructor() {
    effect(() => {
      this.checkout.due();
      untracked(() => {
        this.step.set('choose');
        this.method.set('Card');
      });
    });
  }

  protected async pay(due: Due): Promise<void> {
    this.step.set('processing');
    // A short pause, so the steps can be followed.
    const shown = new Promise(done => setTimeout(done, 1200));
    try {
      const [reference] = await Promise.all([due.charge(), shown]);
      this.reference.set(reference);
      this.step.set('paid');
    } catch (e) {
      this.fail(errorMessage(e));
    }
  }

  protected fail(reason: string): void {
    this.problem.set(reason);
    this.step.set('failed');
  }
}
