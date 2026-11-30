import { Component, OnInit } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AvailabilityService } from '../../core/availability.service';
import { DoctorDirectoryService } from '../../core/doctor-directory.service';
import { DoctorProfile } from '../../core/profile-api.models';
import { AvailableSlot } from '../../core/scheduling-api.models';

@Component({ selector: 'app-doctor-profile', templateUrl: './doctor-profile.component.html' })
export class DoctorProfileComponent implements OnInit {
  doctor?: DoctorProfile;
  slots: AvailableSlot[] = [];
  selectedDate = new Date();
  isLoading = true;
  hasError = false;

  constructor(private readonly route: ActivatedRoute, private readonly directory: DoctorDirectoryService, private readonly availability: AvailabilityService) {}

  ngOnInit(): void {
    const doctorId = this.route.snapshot.paramMap.get('doctorId');
    if (!doctorId) { this.hasError = true; this.isLoading = false; return; }
    this.directory.getDoctor(doctorId).subscribe({
      next: doctor => { this.doctor = doctor; this.loadSlots(); },
      error: () => { this.hasError = true; this.isLoading = false; }
    });
  }

  loadSlots(): void {
    if (!this.doctor) return;
    this.isLoading = true;
    this.hasError = false;
    const from = new Date(this.selectedDate);
    from.setHours(0, 0, 0, 0);
    const to = new Date(from);
    to.setDate(to.getDate() + 7);
    this.availability.listAvailableSlots(this.doctor.doctorId, from, to).subscribe({
      next: slots => { this.slots = slots; this.isLoading = false; },
      error: () => { this.hasError = true; this.isLoading = false; }
    });
  }

  changeWeek(direction: number): void {
    const next = new Date(this.selectedDate);
    next.setDate(next.getDate() + direction * 7);
    this.selectedDate = next;
    this.loadSlots();
  }

  specialtiesLabel(): string { return this.doctor?.specialties.map(specialty => specialty.name).join(' · ') ?? ''; }
}
