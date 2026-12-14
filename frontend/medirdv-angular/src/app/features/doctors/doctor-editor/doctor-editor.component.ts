import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { catchError, forkJoin, of, throwError } from 'rxjs';
import { DoctorEditorService } from '../../../core/profiles/doctor-editor.service';
import { DoctorProfile, DoctorProfileInput, SpecialtyRef } from '../../../core/profiles/profile-api.models';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';

type EditorState = 'loading' | 'signed-out' | 'forbidden' | 'error' | 'ready';

@Component({ selector: 'app-doctor-editor', templateUrl: './doctor-editor.component.html' })
export class DoctorEditorComponent implements OnInit, OnDestroy {
  state: EditorState = 'loading';
  profile?: DoctorProfile;
  specialties: SpecialtyRef[] = [];
  selected = new Set<string>();
  saving = false;
  /** Once the page is gone, a late result still informs but offers no action against it. */
  private destroyed = false;
  readonly form = this.fb.nonNullable.group({
    displayName: ['', [Validators.required, Validators.maxLength(120)]],
    bio: ['', [Validators.maxLength(3000)]],
    phone: ['', [Validators.maxLength(40)]]
  });

  constructor(private readonly fb: FormBuilder, private readonly editor: DoctorEditorService, private readonly session: SessionService, private readonly toasts: ToastService) {}

  ngOnInit(): void { this.load(); }
  ngOnDestroy(): void { this.destroyed = true; }

  load(): void {
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('DOCTOR')) { this.state = 'forbidden'; return; }
    this.state = 'loading';
    forkJoin({
      profile: this.editor.get(session).pipe(catchError((error: HttpErrorResponse) => error.status === 404 ? of(undefined) : throwError(() => error))),
      catalog: this.editor.specialties()
    }).subscribe({
      next: ({ profile, catalog }) => {
        this.profile = profile;
        this.specialties = [...catalog];
        for (const specialty of profile?.specialties ?? []) {
          if (!this.specialties.some(item => item.specialtyId === specialty.specialtyId)) this.specialties.push(specialty);
        }
        this.selected = new Set((profile?.specialties ?? []).map(item => item.specialtyId));
        this.form.setValue({ displayName: profile?.displayName ?? '', bio: profile?.bio ?? '', phone: profile?.phone ?? '' });
        this.state = 'ready';
      },
      error: (error: HttpErrorResponse) => this.handleAccessError(error, 'error')
    });
  }

  setSpecialty(id: string, checked: boolean): void {
    if (checked) this.selected.add(id); else this.selected.delete(id);
  }

  save(): void {
    const session = this.session.current;
    if (!session || this.state !== 'ready' || this.saving) return;
    this.toasts.dismissKey('doctor-profile');
    const values = this.form.getRawValue();
    if (this.form.invalid || !values.displayName.trim()) { this.form.markAllAsTouched(); return; }
    const input: DoctorProfileInput = { displayName: values.displayName.trim() };
    const bio = values.bio.trim(), phone = values.phone.trim();
    if (!this.profile ? !!bio : bio !== (this.profile.bio ?? '')) input.bio = bio;
    if (!this.profile ? !!phone : phone !== (this.profile.phone ?? '')) input.phone = phone;
    const current = this.profile?.specialties.map(item => item.specialtyId) ?? [];
    if (current.length !== this.selected.size || current.some(id => !this.selected.has(id))) input.specialtyIds = [...this.selected];
    this.saving = true;
    this.editor.save(session, input, this.specialties).subscribe({
      next: profile => {
        this.saving = false;
        this.profile = profile;
        this.form.setValue({ displayName: profile.displayName, bio: profile.bio ?? '', phone: profile.phone ?? '' });
        this.selected = new Set(profile.specialties.map(item => item.specialtyId));
        this.toasts.success('Votre profil est à jour', undefined, 'doctor-profile');
      },
      error: (error: HttpErrorResponse) => {
        this.saving = false;
        if (error.status === 401 || error.status === 403) this.handleAccessError(error, 'ready');
        else this.toasts.uncertain('Enregistrement à vérifier', 'Nous ne pouvons pas confirmer l’enregistrement. Rechargez votre profil pour vérifier vos informations.', this.destroyed ? undefined : { label: 'Actualiser', run: () => this.load() }, 'doctor-profile');
      }
    });
  }

  private handleAccessError(error: HttpErrorResponse, fallback: EditorState): void {
    if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
    else if (error.status === 403) this.state = 'forbidden';
    else this.state = fallback;
  }
}
