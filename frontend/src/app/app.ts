import { ChangeDetectionStrategy, Component, effect, inject, untracked } from '@angular/core';
import { Router, RouterOutlet } from '@angular/router';
import { Auth } from './core/auth';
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

  constructor() {
    // Leave private pages when the login ends.
    effect(() => {
      if (!this.auth.session() && PRIVATE_PATHS.includes(untracked(() => this.router.url))) {
        this.router.navigateByUrl('/login');
      }
    });
  }
}
