import { inject } from '@angular/core';
import { CanActivateFn, Router, Routes } from '@angular/router';
import { Auth } from './core/auth';
import { Admin } from './features/admin/admin';
import { Bookings } from './features/bookings/bookings';
import { Classes } from './features/classes/classes';
import { Home } from './features/home/home';
import { Login } from './features/login/login';
import { MembershipPage } from './features/membership/membership';
import { PlanPage } from './features/plan/plan';
import { Messages } from './features/messages/messages';
import { Profile } from './features/profile/profile';
import { Race } from './features/race/race';

/** Sends visitors who are not logged in to the login page. The server still checks every request. */
const loggedIn: CanActivateFn = () => inject(Auth).session() ? true : inject(Router).parseUrl('/login');

const adminOnly: CanActivateFn = () => inject(Auth).session()?.role === 'ADMIN' ? true : inject(Router).parseUrl('/');

export const routes: Routes = [
  { path: '', component: Home },
  { path: 'classes', component: Classes },
  { path: 'login', component: Login },
  { path: 'lab', component: Race, canActivate: [loggedIn] },
  { path: 'plan', component: PlanPage, canActivate: [loggedIn] },
  { path: 'bookings', component: Bookings, canActivate: [loggedIn] },
  { path: 'membership', component: MembershipPage, canActivate: [loggedIn] },
  { path: 'messages', component: Messages, canActivate: [loggedIn] },
  { path: 'profile', component: Profile, canActivate: [loggedIn] },
  { path: 'admin', component: Admin, canActivate: [loggedIn, adminOnly] },
  { path: '**', redirectTo: '' }
];
