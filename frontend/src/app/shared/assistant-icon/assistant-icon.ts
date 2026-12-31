import { ChangeDetectionStrategy, Component } from '@angular/core';

/** Marks the automated assistant, so it is not mistaken for a chat with a person. */
@Component({
  selector: 'app-assistant-icon',
  templateUrl: './assistant-icon.html',
  host: { class: 'd-inline-flex' },
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AssistantIcon {}
