import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { SessionService } from './session.service';

/** Signed-in patients and doctors skip the public home page and land in their own space. */
export const redirectSignedInGuard: CanActivateFn = () => {
  const roles = inject(SessionService).current?.roles ?? [];
  const router = inject(Router);
  if (roles.includes('PATIENT')) return router.parseUrl('/patient');
  if (roles.includes('DOCTOR')) return router.parseUrl('/doctor');
  return true;
};
