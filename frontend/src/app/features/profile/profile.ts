import { RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { Avatar } from '../../core/avatar';
import { errorMessage } from '../../core/errors';
import { Account, Membership, MyBooking } from '../../core/models';
import { day, time } from '../../shared/format';
import { Icon } from '../../shared/icon/icon';

@Component({
  selector: 'app-profile',
  imports: [RouterLink, ReactiveFormsModule, Icon],
  templateUrl: './profile.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Profile {
  private readonly api = inject(Api);
  private readonly auth = inject(Auth);
  protected readonly avatar = inject(Avatar);
  protected readonly photoError = signal('');
  protected readonly day = day;
  protected readonly account = signal<Account | null>(null);
  protected readonly membership = signal<Membership | null>(null);
  protected readonly busy = signal(false);
  protected readonly status = signal('');
  protected readonly error = signal('');
  protected readonly time = time;
  private readonly bookings = signal<MyBooking[]>([]);
  private readonly paid = computed(() => this.bookings().filter(b => b.status === 'CONFIRMED'));
  private readonly upcoming = computed(() => this.paid()
    .filter(b => Date.parse(b.startsAt) > Date.now())
    .sort((a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt)));
  protected readonly nextClass = computed(() => this.upcoming()[0]);
  /** From the latest bookings the server keeps showing, so it is a recent picture, not a lifetime total. */
  protected readonly activity = computed(() => {
    const counts = new Map<string, number>();
    for (const b of this.paid()) counts.set(b.title, (counts.get(b.title) ?? 0) + 1);
    return [
      { label: 'Classes done', value: String(this.paid().length - this.upcoming().length) },
      { label: 'Coming up', value: String(this.upcoming().length) },
      { label: 'Favourite', value: [...counts].sort((a, b) => b[1] - a[1])[0]?.[0] ?? '–' }
    ];
  });
  protected readonly daysLeft = computed(() => {
    const until = this.membership()?.validUntil;
    return until ? Math.max(0, Math.ceil((Date.parse(until) - Date.now()) / 86_400_000)) : 0;
  });
  protected readonly passwordStatus = signal('');
  protected readonly passwordError = signal('');
  protected readonly password = new FormGroup({
    current: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    next: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(8), Validators.maxLength(72)]
    }),
    again: new FormControl('', { nonNullable: true })
  });
  protected readonly name = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.maxLength(60)]
  });

  constructor() {
    this.load();
  }

  protected async upload(input: HTMLInputElement): Promise<void> {
    const file = input.files?.[0];
    input.value = '';
    if (file) await this.changePhoto(() => this.avatar.save(file));
  }

  protected async removePhoto(): Promise<void> {
    await this.changePhoto(() => this.avatar.remove());
  }

  private async changePhoto(change: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.photoError.set('');
    try {
      await change();
    } catch (e) {
      this.photoError.set(e instanceof Error && !('status' in e) ? e.message : errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }

  protected async changePassword(): Promise<void> {
    const { current, next, again } = this.password.getRawValue();
    this.passwordStatus.set('');
    this.passwordError.set('');
    if (this.password.invalid) {
      this.passwordError.set('Enter your current password, and a new one of 8 to 72 characters.');
      return;
    }
    if (next !== again) {
      this.passwordError.set('The two new passwords are not the same.');
      return;
    }
    this.busy.set(true);
    try {
      this.auth.set(await this.api.changePassword(current, next));
      this.password.reset();
      this.passwordStatus.set('Password changed. Other devices have to log in again.');
    } catch (e) {
      this.passwordError.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }

  protected async save(): Promise<void> {
    const name = this.name.value.trim();
    if (!name || this.name.invalid) {
      this.name.markAsTouched();
      return;
    }
    this.busy.set(true);
    this.status.set('');
    this.error.set('');
    try {
      const account = await this.api.rename(name);
      this.account.set(account);
      const session = this.auth.session();
      if (session) this.auth.set({ ...session, name: account.name });
      this.status.set('Your name has been updated.');
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }

  private async load(): Promise<void> {
    try {
      const account = await this.api.profile();
      this.account.set(account);
      this.name.setValue(account.name);
      if (account.role === 'MEMBER') {
        const [membership, bookings] = await Promise.all([this.api.membership(), this.api.mine()]);
        this.membership.set(membership);
        this.bookings.set(bookings);
      }
    } catch (e) {
      this.error.set(errorMessage(e));
    }
  }
}
