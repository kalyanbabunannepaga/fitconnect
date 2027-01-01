import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Api } from '../../../core/api';
import { errorMessage } from '../../../core/errors';
import { Timetable } from '../../../core/timetable';

/** Adds one class to the timetable. */
@Component({
  selector: 'app-admin-slot-form',
  imports: [ReactiveFormsModule],
  templateUrl: './slot-form.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AdminSlotForm {
  private readonly api = inject(Api);
  private readonly timetable = inject(Timetable);
  protected readonly status = signal('');
  protected readonly adding = signal(false);
  protected readonly slot = inject(FormBuilder).nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(80)]],
    trainer: ['', [Validators.required, Validators.maxLength(80)]],
    startsAt: ['', Validators.required],
    capacity: [15, [Validators.required, Validators.min(1), Validators.max(200)]]
  });

  protected async addSlot(): Promise<void> {
    if (this.slot.invalid) {
      this.slot.markAllAsTouched();
      return;
    }
    if (this.adding()) return;
    this.adding.set(true);
    const value = this.slot.getRawValue();
    try {
      await this.api.addSlot({ ...value, startsAt: new Date(value.startsAt).toISOString() });
      this.slot.reset();
      this.timetable.changed();
      this.status.set('Slot added.');
    } catch (e) {
      this.status.set(errorMessage(e));
    } finally {
      this.adding.set(false);
    }
  }
}
