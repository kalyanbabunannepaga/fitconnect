import { ChangeDetectionStrategy, Component } from '@angular/core';
import { AdminClasses } from './classes/classes';
import { AdminDelivery } from './delivery/delivery';
import { AdminDemand } from './demand/demand';
import { AdminMembers } from './members/members';
import { AdminSlotForm } from './slot-form/slot-form';
import { AdminThreads } from './threads/threads';

/** The admin's page. Each part loads and changes its own data. */
@Component({
  selector: 'app-admin',
  imports: [AdminClasses, AdminDelivery, AdminDemand, AdminMembers, AdminSlotForm, AdminThreads],
  templateUrl: './admin.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Admin {}
