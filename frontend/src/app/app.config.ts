import { ApplicationConfig, provideAppInitializer, inject, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideHttpClient, withXsrfConfiguration, withFetch } from '@angular/common/http';
import { routes } from './app.routes';
import { AuthService } from './core/auth.service';
import { HIKE_SERVICE } from './core/hike.service.token';
import { HttpHikeService } from './core/hike.service';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    provideHttpClient(
      withFetch(),
      withXsrfConfiguration({
        cookieName: 'XSRF-TOKEN',
        headerName: 'X-XSRF-TOKEN'
      })
    ),
    { provide: HIKE_SERVICE, useClass: HttpHikeService },
    provideAppInitializer(() => inject(AuthService).bootstrap())
  ]
};