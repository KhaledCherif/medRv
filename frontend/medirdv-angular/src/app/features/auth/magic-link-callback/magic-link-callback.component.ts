import { Component, OnInit } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { SessionService } from '../../../core/auth/session.service';
import { MagicLinkConsumeResponse } from '../../../core/auth/auth-api.models';
import { BookingContextService } from '../../../core/appointments/booking-context.service';
import { PatientProfileService } from '../../../core/profiles/patient-profile.service';
import { DoctorEditorService } from '../../../core/profiles/doctor-editor.service';
import { HttpErrorResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import { FormControl, Validators } from '@angular/forms';
import { Location } from '@angular/common';

type CallbackState = 'loading' | 'success' | 'mfa' | 'error';

@Component({ selector: 'app-magic-link-callback', templateUrl: './magic-link-callback.component.html' })
export class MagicLinkCallbackComponent implements OnInit {
  state: CallbackState = 'loading';
  errorMessage?: string;
  profileState: 'loading' | 'existing' | 'missing' | 'error' = 'loading';
  readonly mfaCode = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(/^[0-9]{6}$/)] });
  mfaLoading = false;
  mfaError = '';
  private challengeToken?: string;
  private challengeExpiresAt = 0;

  constructor(private readonly route: ActivatedRoute, private readonly auth: AuthService, private readonly session: SessionService, readonly booking: BookingContextService, private readonly profiles: PatientProfileService, private readonly doctorProfiles: DoctorEditorService, private readonly location: Location) {}

  get isPatient(): boolean { return this.session.current?.roles.includes('PATIENT') ?? false; }
  get isDoctor(): boolean { return this.session.current?.roles.includes('DOCTOR') ?? false; }

  ngOnInit(): void {
    const token = this.route.snapshot.queryParamMap.get('token');
    if (!token) {
      this.state = 'error';
      this.errorMessage = 'Ce lien de connexion est incomplet. Demandez un nouveau lien.';
      return;
    }
    this.location.replaceState('/auth/magic-link');
    this.auth.consumeMagicLink(token).subscribe({
      next: response => this.handleResponse(response),
      error: () => { this.state = 'error'; this.errorMessage = 'Ce lien est invalide, expiré ou ne peut pas être utilisé. Demandez un nouveau lien.'; }
    });
  }

  private handleResponse(response: MagicLinkConsumeResponse): void {
    if ('mfaRequired' in response) {
      this.session.clear();
      this.challengeToken = response.challengeToken;
      this.challengeExpiresAt = Date.now() + response.expiresIn * 1000;
      this.state = 'mfa'; return;
    }
    this.session.start(response);
    this.state = 'success';
    if (this.isPatient || this.isDoctor) this.checkProfile();
  }

  verifyMfa(): void {
    this.mfaCode.markAsTouched();
    if (this.mfaLoading || this.mfaCode.invalid) return;
    if (!this.challengeToken || Date.now() >= this.challengeExpiresAt) {
      this.challengeToken = undefined;
      this.mfaError = 'Cette vérification a expiré. Demandez un nouveau lien de connexion.';
      return;
    }
    this.mfaLoading = true; this.mfaError = '';
    this.auth.verifyMfa(this.challengeToken, this.mfaCode.value).subscribe({
      next: response => {
        this.mfaLoading = false;
        this.challengeToken = undefined; this.mfaCode.reset();
        this.handleResponse(response);
      },
      error: (error: HttpErrorResponse) => {
        this.mfaLoading = false;
        this.mfaError = error.status === 401
          ? 'Le code ou la vérification n’a pas été accepté. Réessayez ou demandez un nouveau lien.'
          : error.status === 429
            ? 'Trop de tentatives. Patientez avant de réessayer.'
            : 'La vérification est indisponible. Réessayez ou demandez un nouveau lien.';
      }
    });
  }

  checkProfile(): void {
    const session = this.session.current;
    if (!session) return;
    this.profileState = 'loading';
    const request: Observable<unknown> = this.isPatient ? this.profiles.get(session) : this.doctorProfiles.get(session);
    request.subscribe({
      next: () => { this.profileState = 'existing'; },
      error: (error: HttpErrorResponse) => {
        if (error.status === 404) this.profileState = 'missing';
        else if (error.status === 401) { this.session.clear(); this.state = 'error'; this.errorMessage = 'Votre session a expiré. Demandez un nouveau lien.'; }
        else this.profileState = 'error';
      }
    });
  }
}
