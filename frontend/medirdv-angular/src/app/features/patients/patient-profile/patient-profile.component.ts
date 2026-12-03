import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { BookingContextService } from '../../../core/appointments/booking-context.service';
import { PatientProfile, PatientProfileInput, PatientProfilePatch } from '../../../core/profiles/profile-api.models';
import { PatientProfileService } from '../../../core/profiles/patient-profile.service';
import { SessionService } from '../../../core/auth/session.service';

type State = 'loading' | 'signed-out' | 'forbidden' | 'load-error' | 'form';

@Component({ selector: 'app-patient-profile', templateUrl: './patient-profile.component.html' })
export class PatientProfileComponent implements OnInit {
  state: State = 'loading';
  profile?: PatientProfile;
  isNew = false;
  saving = false;
  success = false;
  errorMessage?: string;
  readonly form = this.fb.nonNullable.group({
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    phone: ['', [Validators.maxLength(40)]],
    insuranceNumber: ['', [Validators.maxLength(100)]]
  });

  constructor(private readonly fb: FormBuilder, private readonly profiles: PatientProfileService,
    private readonly session: SessionService, readonly booking: BookingContextService) {}

  ngOnInit(): void { this.load(); }

  load(): void {
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('PATIENT')) { this.state = 'forbidden'; return; }
    this.state = 'loading';
    this.profiles.get(session).subscribe({
      next: profile => { this.profile = profile; this.isNew = false; this.setForm(profile); this.state = 'form'; },
      error: (error: HttpErrorResponse) => {
        if (error.status === 404) { this.isNew = true; this.profile = undefined; this.state = 'form'; }
        else this.handleAccessError(error, 'load-error');
      }
    });
  }

  save(): void {
    const session = this.session.current;
    if (!session || this.saving || this.state !== 'form') return;
    this.success = false;
    this.errorMessage = undefined;
    const values = this.form.getRawValue();
    if (this.form.invalid || !values.firstName.trim() || !values.lastName.trim()) {
      this.form.markAllAsTouched();
      return;
    }
    const input: PatientProfileInput = { firstName: values.firstName.trim(), lastName: values.lastName.trim() };
    const phone = values.phone.trim();
    if (phone || (!this.isNew && this.profile?.phone)) input.phone = phone;
    const insurance = values.insuranceNumber.trim();
    if (insurance && (this.isNew || insurance !== this.profile?.insuranceNumber)) input.insuranceNumber = insurance;
    const patch: PatientProfilePatch = {};
    if (!this.isNew && this.profile) {
      if (input.firstName !== this.profile.firstName) patch.firstName = input.firstName;
      if (input.lastName !== this.profile.lastName) patch.lastName = input.lastName;
      if (input.phone !== undefined && input.phone !== (this.profile.phone ?? '')) patch.phone = input.phone;
      if (input.insuranceNumber) patch.insuranceNumber = input.insuranceNumber;
      if (!Object.keys(patch).length) { this.setForm(this.profile); this.success = true; return; }
    }
    this.saving = true;
    const request = this.isNew ? this.profiles.create(session, input) : this.profiles.update(session, patch);
    request.subscribe({
      next: profile => { this.saving = false; this.profile = profile; this.isNew = false; this.setForm(profile); this.success = true; },
      error: (error: HttpErrorResponse) => {
        this.saving = false;
        if (error.status === 401 || error.status === 403) { this.handleAccessError(error, 'form'); return; }
        const code = error.error?.code;
        if (error.status === 409 && code === 'INSURANCE_NUMBER_IN_USE') { this.errorMessage = 'Ce numéro d’assurance est déjà associé à un autre compte. Aucune modification enregistrée.'; return; }
        if (error.status === 422 && code === 'MEMBERSHIP_NOT_FOUND') this.errorMessage = 'Numéro d’assurance introuvable. Aucune modification enregistrée ; vérifiez le numéro puis réessayez.';
        else if (error.status === 422 && code === 'MEMBERSHIP_INACTIVE') this.errorMessage = 'Cette assurance est inactive. Aucune modification enregistrée ; vérifiez votre situation puis réessayez.';
        else if (error.status === 503 && insurance && (code === 'MEMBERSHIP_VERIFICATION_UNAVAILABLE' || code === 'SERVICE_UNAVAILABLE')) this.errorMessage = 'La vérification de l’assurance est indisponible. Aucune modification enregistrée ; réessayez ou retirez le numéro pour enregistrer les autres informations.';
        else this.errorMessage = 'Nous ne pouvons pas confirmer l’enregistrement. Rechargez votre profil pour vérifier vos informations.';
      }
    });
  }

  private setForm(profile: PatientProfile): void {
    this.form.setValue({ firstName: profile.firstName, lastName: profile.lastName, phone: profile.phone ?? '', insuranceNumber: profile.insuranceNumber ?? '' });
    this.form.markAsPristine();
  }

  private handleAccessError(error: HttpErrorResponse, fallback: State): void {
    if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
    else if (error.status === 403) this.state = 'forbidden';
    else this.state = fallback;
  }
}
