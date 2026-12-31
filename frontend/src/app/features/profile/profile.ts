import { RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { Avatar } from '../../core/avatar';
import { errorMessage } from '../../core/errors';
import { Account, Membership } from '../../core/models';
import { day } from '../../shared/format';

@Component({
  selector: 'app-profile',
  imports: [RouterLink, ReactiveFormsModule],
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
      if (account.role === 'MEMBER') this.membership.set(await this.api.membership());
    } catch (e) {
      this.error.set(errorMessage(e));
    }
  }
}
