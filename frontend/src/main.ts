import { bootstrapApplication } from '@angular/platform-browser';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideAppInitializer, inject } from '@angular/core';
import { provideRouter, withHashLocation, withInMemoryScrolling } from '@angular/router';
import { App } from './app/app';
import { routes } from './app/app.routes';
import { Auth } from './app/core/auth';
import { authInterceptor } from './app/core/auth.interceptor';
import { followSystemTheme } from './app/core/theme';

followSystemTheme();

bootstrapApplication(App, { providers: [
    provideHttpClient(withInterceptors([authInterceptor])),
    provideRouter(routes, withHashLocation(), withInMemoryScrolling({ scrollPositionRestoration: 'top' })),
    // Brings back the login before the first page is chosen.
    provideAppInitializer(() => inject(Auth).restore())
  ]
}).catch(console.error);
