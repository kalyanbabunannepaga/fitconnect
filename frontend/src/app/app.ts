import { ChangeDetectionStrategy, Component, effect, inject, untracked } from '@angular/core';
import { Router, RouterOutlet } from '@angular/router';
import { Auth } from './core/auth';
import { Checkout } from './core/checkout';
import { Confirm } from './core/confirm';
import { fitChatsAboveKeyboard } from './core/keyboard';
import { Assistant } from './features/assistant/assistant';
import { Navbar } from './layout/navbar/navbar';
import { CheckoutDialog } from './shared/checkout-dialog/checkout-dialog';
import { ConfirmDialog } from './shared/confirm-dialog/confirm-dialog';

const PRIVATE_PATHS = ['/bookings', '/membership', '/messages', '/admin', '/profile', '/lab', '/plan'];

@Component({
  selector: 'app-root',
  imports: [Assistant, CheckoutDialog, ConfirmDialog, Navbar, RouterOutlet],
  templateUrl: './app.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class App {
  protected readonly auth = inject(Auth);
  private readonly router = inject(Router);
  private readonly checkout = inject(Checkout);
  private readonly confirm = inject(Confirm);

  constructor() {
    fitChatsAboveKeyboard();
    // Leave private pages when the login ends, and close open windows so the next person never sees them.
    effect(() => {
      if (this.auth.session()) return;
      untracked(() => {
        this.checkout.due()?.finish(false);
        this.confirm.question()?.answer(false);
        if (PRIVATE_PATHS.includes(this.router.url)) this.router.navigateByUrl('/login');
      });
    });
  }
}
