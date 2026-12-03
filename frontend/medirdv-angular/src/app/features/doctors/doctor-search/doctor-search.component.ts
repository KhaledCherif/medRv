import { Component, OnInit } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { DoctorDirectoryService } from '../../../core/profiles/doctor-directory.service';
import { DoctorSummary, SpecialtyRef } from '../../../core/profiles/profile-api.models';

@Component({
  selector: 'app-doctor-search',
  templateUrl: './doctor-search.component.html'
})
export class DoctorSearchComponent implements OnInit {
  readonly form = this.formBuilder.nonNullable.group({ q: '', specialtyId: '' });
  doctors: DoctorSummary[] = [];
  specialties: SpecialtyRef[] = [];
  isLoading = true;
  hasError = false;
  totalItems = 0;

  constructor(private readonly formBuilder: FormBuilder, private readonly directory: DoctorDirectoryService) {}

  ngOnInit(): void {
    this.directory.listSpecialties().subscribe({ next: specialties => this.specialties = specialties, error: () => this.hasError = true });
    this.search();
  }

  search(): void {
    this.isLoading = true;
    this.hasError = false;
    const value = this.form.getRawValue();
    this.directory.searchDoctors({ q: value.q || undefined, specialtyId: value.specialtyId || undefined, page: 0, size: 12 }).subscribe({
      next: result => { this.doctors = result.items; this.totalItems = result.totalItems; this.isLoading = false; },
      error: () => { this.doctors = []; this.isLoading = false; this.hasError = true; }
    });
  }

  reset(): void {
    this.form.reset({ q: '', specialtyId: '' });
    this.search();
  }

  specialtiesLabel(doctor: DoctorSummary): string {
    return doctor.specialties.map(specialty => specialty.name).join(' · ');
  }
}
