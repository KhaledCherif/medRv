import { Component, OnDestroy, OnInit } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { Subscription } from 'rxjs';
import { DoctorDirectoryService } from '../../../core/profiles/doctor-directory.service';
import { DoctorSummary, SpecialtyRef } from '../../../core/profiles/profile-api.models';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

@Component({
  selector: 'app-doctor-search',
  templateUrl: './doctor-search.component.html'
})
export class DoctorSearchComponent implements OnInit, OnDestroy {
  readonly form = this.formBuilder.nonNullable.group({ q: '', specialtyId: '' });
  doctors: DoctorSummary[] = [];
  specialties: SpecialtyRef[] = [];
  isLoading = true;
  hasError = false;
  totalItems = 0;
  private linkSubscription?: Subscription;
  private searchSubscription?: Subscription;

  constructor(
    private readonly formBuilder: FormBuilder,
    private readonly directory: DoctorDirectoryService,
    private readonly route: ActivatedRoute,
    private readonly router: Router
  ) {}

  /** The link is the source of truth: the home page, the header and Back all land on the right results. */
  ngOnInit(): void {
    this.directory.listSpecialties().subscribe({ next: specialties => this.specialties = specialties, error: () => this.hasError = true });
    this.linkSubscription = this.route.queryParamMap.subscribe(params => {
      this.form.setValue(this.filtersFrom(params));
      this.search();
    });
  }

  ngOnDestroy(): void {
    this.linkSubscription?.unsubscribe();
    this.searchSubscription?.unsubscribe();
  }

  get hasFilters(): boolean {
    const value = this.form.getRawValue();
    return !!(value.q.trim() || value.specialtyId);
  }

  /** Writes the filters into the link; the link change runs the search. An unchanged link searches directly. */
  applyFilters(): void {
    const value = this.form.getRawValue();
    const q = value.q.trim();
    const queryParams: Record<string, string> = {};
    if (q) queryParams['q'] = q;
    if (value.specialtyId) queryParams['specialty'] = value.specialtyId;
    const current = this.route.snapshot.queryParamMap;
    if ((current.get('q') ?? '') === q && (current.get('specialty') ?? '') === value.specialtyId) { this.search(); return; }
    void this.router.navigate([], { relativeTo: this.route, queryParams });
  }

  search(): void {
    this.isLoading = true;
    this.hasError = false;
    const value = this.form.getRawValue();
    this.searchSubscription?.unsubscribe();
    this.searchSubscription = this.directory.searchDoctors({ q: value.q.trim() || undefined, specialtyId: value.specialtyId || undefined, page: 0, size: 12 }).subscribe({
      next: result => { this.doctors = result.items; this.totalItems = result.totalItems; this.isLoading = false; },
      error: () => { this.doctors = []; this.isLoading = false; this.hasError = true; }
    });
  }

  reset(): void {
    this.form.reset({ q: '', specialtyId: '' });
    this.applyFilters();
  }

  private filtersFrom(params: ParamMap): { q: string; specialtyId: string } {
    const specialty = params.get('specialty') ?? '';
    // The API answers 400 to a malformed id, which would leave the page stuck on a retry that can't succeed.
    return { q: params.get('q') ?? '', specialtyId: UUID.test(specialty) ? specialty : '' };
  }

  specialtiesLabel(doctor: DoctorSummary): string {
    return doctor.specialties.map(specialty => specialty.name).join(' · ');
  }
}
