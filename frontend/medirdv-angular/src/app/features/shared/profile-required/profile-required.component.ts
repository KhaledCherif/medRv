import { Component } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';

/** The doctor services answer 403 PROFILE_REQUIRED when the account is a doctor but has no professional profile yet. */
export function isProfileRequired(error: HttpErrorResponse): boolean {
  return error.status === 403 && error.error?.code === 'PROFILE_REQUIRED';
}

@Component({
  selector: 'app-profile-required',
  template: `
    <section class="mt-8 rounded-3xl bg-white p-8 shadow-soft" role="alert">
      <h2 class="text-xl font-bold text-navy">Complétez votre profil professionnel</h2>
      <p class="mt-2 max-w-2xl text-slate-600">Votre compte médecin est prêt. Enregistrez votre profil professionnel pour accéder à vos rendez-vous, vos demandes et vos disponibilités.</p>
      <a routerLink="/doctor/profile" class="focus-ring mt-6 inline-flex min-h-[48px] items-center justify-center rounded-xl bg-teal-ink px-6 font-bold text-white transition-colors hover:bg-navy">Compléter mon profil</a>
    </section>
  `
})
export class ProfileRequiredComponent {}
