import { inject } from '@angular/core';
import { CanActivateFn, Router, Routes } from '@angular/router';
import { Auth } from './core/auth';
import { Classes } from './features/classes/classes';
import { Home } from './features/home/home';

/** Sends visitors who are not logged in to the login page. The server still checks every request. */
const loggedIn: CanActivateFn = () => inject(Auth).session() ? true : inject(Router).parseUrl('/login');

/** Someone already logged in has no use for the login form, and it would sit under their full menu. */
const loggedOut: CanActivateFn = () => inject(Auth).session() ? inject(Router).parseUrl('/') : true;

const adminOnly: CanActivateFn = () => inject(Auth).session()?.role === 'ADMIN' ? true : inject(Router).parseUrl('/');

/** Home and the timetable load with the app; the other pages load when first opened. */
export const routes: Routes = [
  { path: '', component: Home, title: 'FitConnect' },
  { path: 'classes', component: Classes, title: 'Plan of actions · FitConnect' },
  { path: 'login', title: 'Log in · FitConnect', canActivate: [loggedOut],
    loadComponent: () => import('./features/login/login').then(m => m.Login) },
  { path: 'lab', title: 'Under the hood · FitConnect', canActivate: [loggedIn],
    loadComponent: () => import('./features/race/race').then(m => m.Race) },
  { path: 'plan', title: 'My plan · FitConnect', canActivate: [loggedIn],
    loadComponent: () => import('./features/plan/plan').then(m => m.PlanPage) },
  { path: 'bookings', title: 'My bookings · FitConnect', canActivate: [loggedIn],
    loadComponent: () => import('./features/bookings/bookings').then(m => m.Bookings) },
  { path: 'membership', title: 'Membership · FitConnect', canActivate: [loggedIn],
    loadComponent: () => import('./features/membership/membership').then(m => m.MembershipPage) },
  { path: 'messages', title: 'Messages · FitConnect', canActivate: [loggedIn],
    loadComponent: () => import('./features/messages/messages').then(m => m.Messages) },
  { path: 'profile', title: 'Profile · FitConnect', canActivate: [loggedIn],
    loadComponent: () => import('./features/profile/profile').then(m => m.Profile) },
  { path: 'admin', title: 'Admin desk · FitConnect', canActivate: [loggedIn, adminOnly],
    loadComponent: () => import('./features/admin/admin').then(m => m.Admin) },
  { path: '**', redirectTo: '' }
];
