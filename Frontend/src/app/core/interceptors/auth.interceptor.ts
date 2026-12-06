import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { AuthService } from '../services/auth.service';
import { environment } from '../../../environments/environment';

/** Dokleja nagłówek Bearer do żądań do naszego API, jeśli jesteśmy zalogowani. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const token = auth.getToken();

  const isApiCall =
    req.url.startsWith(environment.apiUrl + '/api/') ||
    req.url.startsWith('/api/');

  if (token && isApiCall) {
    req = req.clone({
      setHeaders: { Authorization: `Bearer ${token}` },
    });
  }

  return next(req);
};
