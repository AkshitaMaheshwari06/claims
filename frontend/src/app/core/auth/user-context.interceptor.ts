import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { SessionService } from './session.service';

/**
 * Attaches the caller's identity to every API request.
 *
 * Centralised in an interceptor so no component ever has to remember the header — the class of
 * bug where one forgotten call site silently acts as the wrong user. When real authentication
 * arrives this becomes the bearer-token interceptor and nothing else changes.
 */
export const userContextInterceptor: HttpInterceptorFn = (request, next) => {
  const session = inject(SessionService);

  if (!request.url.startsWith('/api/')) {
    return next(request);
  }

  return next(
    request.clone({
      setHeaders: {
        'X-User-Id': session.userId(),
        'X-User-Role': session.role(),
      },
    }),
  );
};
