import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { Auth } from '../../core/auth';
import { Avatar } from '../../core/avatar';
import { Inbox } from '../../core/inbox';
import { Page } from '../../core/models';

@Component({
  selector: 'app-navbar',
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './navbar.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Navbar {
  protected readonly auth = inject(Auth);
  protected readonly inbox = inject(Inbox);
  protected readonly avatar = inject(Avatar);
  private readonly router = inject(Router);
  protected readonly expanded = signal(false);

  protected readonly tabs = computed(() => {
    const role = this.auth.session()?.role;
    // Visitors see no tabs, only the Log in button.
    const tabs: { page: Page; label: string }[] = role ? [{ page: 'classes', label: 'Plan of actions' }] : [];
    if (role === 'MEMBER') {
      tabs.push({ page: 'plan', label: 'AI plan' }, { page: 'bookings', label: 'My bookings' }, { page: 'membership', label: 'Membership' },
        { page: 'messages', label: 'Messages' });
    }
    if (role === 'ADMIN') tabs.push({ page: 'admin', label: 'Admin' });
    if (role) tabs.push({ page: 'lab', label: 'Under the hood' }, { page: 'profile', label: 'Profile' });
    return tabs;
  });

  protected close(): void {
    this.expanded.set(false);
  }

  protected logout(): void {
    this.close();
    this.auth.logout();
    this.router.navigateByUrl('/');
  }
}
