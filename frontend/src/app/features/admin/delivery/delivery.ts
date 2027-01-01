import { TitleCasePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Api } from '../../../core/api';
import { refreshLive } from '../../../core/live';
import { Events } from '../../../core/models';

/** Shows whether the app's event messages are getting through. */
@Component({
  selector: 'app-admin-delivery',
  imports: [TitleCasePipe],
  templateUrl: './delivery.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AdminDelivery {
  private readonly api = inject(Api);
  protected readonly events = signal<Events | null>(null);

  constructor() {
    refreshLive(async () => this.events.set(await this.api.events()));
  }
}
