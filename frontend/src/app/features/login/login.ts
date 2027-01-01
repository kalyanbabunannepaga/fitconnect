import { Confirm } from '../../core/confirm';
import { Router } from '@angular/router';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { errorMessage } from '../../core/errors';

type Mode = 'password' | 'join' | 'code' | 'reset';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule],
  templateUrl: './login.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Login {
  private readonly router = inject(Router);
  private readonly dialog = inject(Confirm);
  private readonly api = inject(Api);
  private readonly auth = inject(Auth);
  protected readonly mode = signal<Mode>('password');
  protected readonly emailCode = signal(false);
  protected readonly sentTo = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly label = computed(() => {
    if (this.needsCode() && !this.sentTo()) return 'Send code';
    if (this.mode() === 'join') return 'Create account';
    return this.mode() === 'reset' ? 'Set new password' : 'Log in';
  });

  /** Controls that the current step does not use are disabled, so they are not validated. */
  protected readonly form = inject(FormBuilder).nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(60)]],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
    code: ['', [Validators.required, Validators.pattern(/^\d{6}$/)]]
  });

  constructor() {
    this.enableFields();
    this.api.loginOptions().then(o => this.emailCode.set(o.emailCode)).catch(() => { /* password login still works */ });
  }

  protected switchTo(mode: Mode): void {
    this.mode.set(mode);
    this.sentTo.set('');
    this.error.set('');
    this.form.controls.code.reset();
    this.form.markAsUntouched();
    this.enableFields();
  }

  protected invalid(field: 'name' | 'email' | 'password' | 'code'): boolean {
    const control = this.form.controls[field];
    return control.touched && control.invalid;
  }

  protected async submit(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { name, email, password, code } = this.form.getRawValue();
    this.busy.set(true);
    this.error.set('');
    try {
      if (this.needsCode() && !this.sentTo()) {
        if (this.mode() === 'join') await this.api.sendSignupCode(email);
        else await this.api.sendCode(email);
        this.sentTo.set(email);
        this.enableFields();
        return;
      }
      const session =
        this.mode() === 'join' ? await this.api.register(name, email, password, this.sentTo() ? code : undefined)
          : this.mode() === 'code' ? await this.api.codeLogin(email, code)
          : this.mode() === 'reset' ? await this.api.resetPassword(email, code, password)
            : await this.api.login(email, password, this.sentTo() ? code : undefined);
      if (!session) {
        // The password is right, but this address was never confirmed. The server has just sent a code.
        this.sentTo.set(email);
        this.enableFields();
        return;
      }
      this.auth.set(session);
      await this.welcome();
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }

  /** A reset asks for the new password only after the code was sent. */
  protected showsPassword(): boolean {
    return !this.needsCode() || this.mode() === 'join' || (this.mode() === 'reset' && !!this.sentTo());
  }

  private needsCode(): boolean {
    // A new account proves its email with a code too, whenever the server can send one.
    return this.mode() === 'code' || this.mode() === 'reset' || (this.mode() === 'join' && this.emailCode());
  }

  private enableFields(): void {
    const { name, password, code } = this.form.controls;
    const uses = [[name, this.mode() === 'join'], [password, this.showsPassword()], [code, !!this.sentTo()]] as const;
    for (const [control, used] of uses) {
      if (used) control.enable();
      else control.disable();
    }
  }

  /** After login, offers the free trial to someone who never had a membership. */
  private async welcome(): Promise<void> {
    try {
      if (this.auth.session()?.role === 'MEMBER') {
        const membership = await this.api.membership();
        if (membership.trialAvailable && await this.dialog.ask(`Try the gym free for ${membership.trialDays} days`,
            'Book classes, reschedule and use the gym assistant. No payment needed for the trial; each class still costs ₹299.',
            'Start free trial', 'Not now')) {
          await this.api.startTrial();
        }
      }
    } catch { /* the Membership tab still offers the trial */ }
    await this.router.navigateByUrl(this.auth.session()?.role === 'ADMIN' ? '/admin' : '/classes');
  }
}
