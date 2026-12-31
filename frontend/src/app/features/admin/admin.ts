import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { Api } from '../../core/api';
import { errorMessage } from '../../core/errors';
import { refreshLive } from '../../core/live';
import { Events, Message, Thread } from '../../core/models';
import { AdminClasses } from './classes/classes';
import { AdminMembers } from './members/members';

@Component({
  selector: 'app-admin',
  imports: [AdminClasses, AdminMembers, ReactiveFormsModule],
  templateUrl: './admin.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Admin {
  private readonly api = inject(Api);
  protected readonly threads = signal<Thread[]>([]);
  protected readonly messages = signal<Message[]>([]);
  protected readonly events = signal<Events | null>(null);
  protected readonly open = signal(0);
  protected readonly status = signal('');
  protected readonly answer = new FormControl('', { nonNullable: true });
  protected readonly slot = inject(FormBuilder).nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(80)]],
    trainer: ['', [Validators.required, Validators.maxLength(80)]],
    startsAt: ['', Validators.required],
    capacity: [15, [Validators.required, Validators.min(1), Validators.max(200)]]
  });

  constructor() {
    refreshLive(() => this.load());
  }

  protected async select(userId: number): Promise<void> {
    this.open.set(userId);
    this.messages.set(await this.api.thread(userId));
  }

  protected async reply(): Promise<void> {
    const body = this.answer.value.trim();
    if (!body) return;
    try {
      await this.api.reply(this.open(), body);
      this.answer.reset();
      await this.load();
    } catch (e) {
      this.status.set(errorMessage(e));
    }
  }

  protected async addSlot(): Promise<void> {
    if (this.slot.invalid) {
      this.slot.markAllAsTouched();
      return;
    }
    const value = this.slot.getRawValue();
    try {
      await this.api.addSlot({ ...value, startsAt: new Date(value.startsAt).toISOString() });
      this.slot.reset();
      this.status.set('Slot added.');
    } catch (e) {
      this.status.set(errorMessage(e));
    }
  }

  private async load(): Promise<void> {
    this.threads.set(await this.api.threads());
    this.events.set(await this.api.events());
    if (this.open()) this.messages.set(await this.api.thread(this.open()));
  }
}
