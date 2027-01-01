import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationStart, Router } from '@angular/router';
import { filter } from 'rxjs';
import { Checkout, Due } from '../../core/checkout';
import { errorMessage } from '../../core/errors';
import { ModalFocus } from '../modal-focus/modal-focus';

type Step = 'choose' | 'processing' | 'paid' | 'failed';

@Component({
  selector: 'app-checkout-dialog',
  imports: [ModalFocus],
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
    // Leaving the page closes the window as Escape would, so it never sits on top of another page.
    inject(Router).events.pipe(filter(e => e instanceof NavigationStart), takeUntilDestroyed()).subscribe(() => {
      const due = this.checkout.due();
      if (due) this.escape(due);
    });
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

  /** Escape does what the window's own button would. While a payment runs there is no way out. */
  protected escape(due: Due): void {
    if (this.step() !== 'processing') due.finish(this.step() === 'paid');
  }

  protected fail(reason: string): void {
    this.problem.set(reason);
    this.step.set('failed');
  }
}
