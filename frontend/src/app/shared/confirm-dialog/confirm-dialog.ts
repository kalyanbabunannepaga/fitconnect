import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Confirm } from '../../core/confirm';

@Component({
  selector: 'app-confirm-dialog',
  templateUrl: './confirm-dialog.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ConfirmDialog {
  protected readonly dialog = inject(Confirm);
}
