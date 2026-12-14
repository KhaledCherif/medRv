import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { FormControl, Validators } from '@angular/forms';
import * as QRCode from 'qrcode';
import { Subject, takeUntil } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';

const MFA_TOAST = 'mfa';

@Component({ selector: 'app-mfa-settings', templateUrl: './mfa-settings.component.html' })
export class MfaSettingsComponent implements OnInit, OnDestroy {
  state: 'loading' | 'ready' | 'signed-out' | 'error' = 'loading';
  enabled = false;
  busy = false;
  setup?: { sharedSecret: string; provisioningUri: string };
  qrData = '';
  error = '';
  mode: 'view' | 'setup' | 'disable' = 'view';
  readonly code = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(/^[0-9]{6}$/)] });
  private destroyed = false;
  private readonly destroyed$ = new Subject<void>();
  private generation = 0;

  constructor(readonly auth: AuthService, private readonly session: SessionService, private readonly toasts: ToastService) {}
  ngOnInit(): void { this.load(); }
  ngOnDestroy(): void { this.destroyed = true; this.destroyed$.next(); this.destroyed$.complete(); this.clearSetup(); }

  load(): void {
    const session = this.session.current;
    this.clearSetup(); this.mode = 'view';
    if (!session) { this.state = 'signed-out'; return; }
    this.state = 'loading';
    this.auth.mfaStatus(session).pipe(takeUntil(this.destroyed$)).subscribe({
      next: result => {
        if (typeof result?.enabled !== 'boolean') { this.state = 'error'; return; }
        this.enabled = result.enabled; this.error = ''; this.state = 'ready';
      },
      error: (error: HttpErrorResponse) => this.handleLoadError(error)
    });
  }

  startSetup(): void {
    const session = this.session.current;
    if (!session || this.busy || this.enabled) return;
    this.busy = true; this.error = ''; this.toasts.dismissKey(MFA_TOAST);
    this.auth.setupMfa(session).pipe(takeUntil(this.destroyed$)).subscribe({
      next: data => {
        this.busy = false;
        if (!data?.sharedSecret || !data.provisioningUri?.startsWith('otpauth://totp/')) { this.toasts.error('Configuration indisponible', 'La configuration reçue est invalide. Réessayez.', undefined, MFA_TOAST); return; }
        this.setup = data; this.mode = 'setup';
        const generation = ++this.generation;
        QRCode.toDataURL(data.provisioningUri, { margin: 2, width: 240 }).then(url => {
          if (!this.destroyed && generation === this.generation) this.qrData = url;
        }).catch(() => { if (!this.destroyed && generation === this.generation) this.error = 'Le QR code est indisponible. Utilisez la clé manuelle.'; });
      },
      error: (error: HttpErrorResponse) => { this.busy = false; this.handleActionError(error); }
    });
  }

  submit(action: 'enable' | 'disable'): void {
    this.code.markAsTouched();
    const session = this.session.current;
    if (!session || this.busy || this.code.invalid || (action === 'enable' && this.mode !== 'setup') || (action === 'disable' && this.mode !== 'disable')) return;
    this.busy = true; this.error = ''; this.toasts.dismissKey(MFA_TOAST);
    this.auth.changeMfa(session, action, this.code.value).pipe(takeUntil(this.destroyed$)).subscribe({
      next: () => {
        this.busy = false; this.clearSetup(); this.mode = 'view'; this.enabled = action === 'enable';
        this.toasts.success(action === 'enable' ? 'Vérification en deux étapes activée' : 'Vérification en deux étapes désactivée', undefined, MFA_TOAST);
      },
      error: (error: HttpErrorResponse) => {
        this.busy = false;
        if (error.status === 429) { this.error = 'Trop de tentatives. Patientez avant de réessayer.'; return; }
        if (error.status === 401 && error.error?.code === 'INVALID_MFA_CODE') { this.error = 'Le code n’a pas été accepté. Vérifiez-le et réessayez.'; return; }
        if (error.status === 400) { this.error = 'Le code ou la demande n’a pas été accepté. Vérifiez le code et réessayez.'; return; }
        if (error.status === 401) { this.clearSetup(); this.session.clear(); this.state = 'signed-out'; return; }
        this.clearSetup(); this.mode = 'view'; this.state = 'error';
        this.error = 'Le résultat est incertain. Actualisez le statut avant de recommencer.';
      }
    });
  }

  cancel(): void { if (!this.busy) { this.clearSetup(); this.mode = 'view'; this.error = ''; } }
  private clearSetup(): void { this.generation++; this.setup = undefined; this.qrData = ''; this.code.reset(); }
  private handleLoadError(error: HttpErrorResponse): void { if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; } else this.state = 'error'; }
  private handleActionError(error: HttpErrorResponse): void { if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; } else this.toasts.error('Configuration indisponible', 'Réessayez dans un instant.', undefined, MFA_TOAST); }
}
