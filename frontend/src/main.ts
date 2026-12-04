import { bootstrapApplication } from '@angular/platform-browser';
import { provideHttpClient } from '@angular/common/http';
import { provideAppInitializer } from '@angular/core';
import { provideRouter, withInMemoryScrolling } from '@angular/router';
import { App } from './app/app';
import { consoleRoutes } from './app/console-routes';
import { AUTH_REQUIRED } from './app/auth-mode';
import { browserWake } from './app/backend-wake';
import { REQUIRE_SESSION } from './console-profile';

bootstrapApplication(App, { providers: [
  {provide: AUTH_REQUIRED, useValue: REQUIRE_SESSION},
  // A tela de espera do index.html fica visível até a API responder (plano gratuito pode estar dormindo).
  provideAppInitializer(() => REQUIRE_SESSION ? browserWake().then(() => undefined) : undefined),
  provideHttpClient(),
  provideRouter(consoleRoutes, withInMemoryScrolling({ scrollPositionRestoration: 'top' }))
] }).catch(console.error);
