import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Confirm } from '../../core/confirm';
import { ModalFocus } from '../modal-focus/modal-focus';

@Component({
  selector: 'app-confirm-dialog',
  imports: [ModalFocus],
  templateUrl: './confirm-dialog.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ConfirmDialog {
  protected readonly dialog = inject(Confirm);
}
