import { ApplicationConfig } from '@angular/core';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { routes } from './app.routes';
import { userContextInterceptor } from './core/auth/user-context.interceptor';

/**
 * Application wiring.
 *
 * `withComponentInputBinding` lets routed components take their route params as `input()`
 * signals, which removes a layer of ActivatedRoute plumbing from every detail screen.
 */
export const appConfig: ApplicationConfig = {
  providers: [
    provideRouter(routes, withComponentInputBinding()),
    provideHttpClient(withInterceptors([userContextInterceptor])),
  ],
};
