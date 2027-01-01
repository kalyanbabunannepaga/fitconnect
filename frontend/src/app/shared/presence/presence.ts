import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { Presence } from '../../core/models';

/** "Active now", "Active 5 mins ago" or "Offline". */
@Component({
  selector: 'app-presence',
  template: `<span class="small" [class.text-success]="label() === 'Active now'"
                   [class.text-body-secondary]="label() !== 'Active now'">● {{ label() }}</span>`,
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PresenceLabel {
  readonly of = input<Presence | null | undefined>();
  protected readonly label = computed(() => label(this.of()));
}

/** An hour or more away reads as offline. */
function label(presence: Presence | null | undefined): string {
  if (presence?.online) return 'Active now';
  const minutes = presence?.minutesAgo;
  if (minutes == null || minutes >= 60) return 'Offline';
  const shown = Math.max(minutes, 1);
  return `Active ${shown} ${shown === 1 ? 'min' : 'mins'} ago`;
}
