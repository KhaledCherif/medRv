import { Component, OnDestroy, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { Subscription } from 'rxjs';
import { AvailabilityService } from '../../../core/scheduling/availability.service';
import { DoctorDirectoryService } from '../../../core/profiles/doctor-directory.service';
import { DoctorProfile } from '../../../core/profiles/profile-api.models';
import { AvailableSlot } from '../../../core/scheduling/scheduling-api.models';
import { BookingContextService } from '../../../core/appointments/booking-context.service';
import { environment } from '../../../../environments/environment';

@Component({ selector: 'app-doctor-profile', templateUrl: './doctor-profile.component.html' })
export class DoctorProfileComponent implements OnInit, OnDestroy {
  doctor?: DoctorProfile;
  slots: AvailableSlot[] = [];
  selectedDate = new Date();
  isLoading = true;
  hasError = false;
  readonly schedulingUnavailable = !environment.useMockProfile && environment.useMockScheduling;
  readonly bookingUnavailable = !environment.useMockScheduling && environment.useMockAppointment;
  selectedSlot?: AvailableSlot;
  private slotRequest?: Subscription;

  constructor(private readonly route: ActivatedRoute, private readonly directory: DoctorDirectoryService, private readonly availability: AvailabilityService, private readonly booking: BookingContextService, private readonly router: Router) {}

  ngOnInit(): void {
    this.loadDoctor();
  }

  ngOnDestroy(): void { this.slotRequest?.unsubscribe(); }

  loadDoctor(): void {
    const doctorId = this.route.snapshot.paramMap.get('doctorId');
    if (!doctorId) { this.hasError = true; this.isLoading = false; return; }
    this.isLoading = true;
    this.hasError = false;
    this.directory.getDoctor(doctorId).subscribe({
      next: doctor => { this.doctor = doctor; if (this.schedulingUnavailable) this.isLoading = false; else this.loadSlots(); },
      error: () => { this.hasError = true; this.isLoading = false; }
    });
  }

  loadSlots(): void {
    if (!this.doctor) return;
    this.slotRequest?.unsubscribe();
    this.selectedSlot = undefined;
    this.isLoading = true;
    this.hasError = false;
    const from = new Date(this.selectedDate);
    from.setHours(0, 0, 0, 0);
    const to = new Date(from);
    to.setDate(to.getDate() + 7);
    this.slotRequest = this.availability.listAvailableSlots(this.doctor.doctorId, from, to).subscribe({
      next: slots => { this.slots = slots.filter(slot => slot.status === 'FREE' && Date.parse(slot.startAt) > Date.now()).sort((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt)); this.isLoading = false; },
      error: () => { this.hasError = true; this.isLoading = false; }
    });
  }

  get dateValue(): string {
    const date = this.selectedDate;
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
  }

  get weekDays(): Date[] {
    return Array.from({ length: 7 }, (_, index) => { const day = new Date(this.selectedDate); day.setHours(0, 0, 0, 0); day.setDate(day.getDate() + index); return day; });
  }

  dayLabel(day: Date): string { return day.toLocaleDateString('fr-FR', { weekday: 'short', day: '2-digit', month: '2-digit' }); }

  slotsForDay(day: Date): AvailableSlot[] {
    return this.slots.filter(slot => { const start = new Date(slot.startAt); return start.getFullYear() === day.getFullYear() && start.getMonth() === day.getMonth() && start.getDate() === day.getDate(); });
  }

  selectDate(value: string): void {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return;
    const [year, month, day] = value.split('-').map(Number);
    const date = new Date(year, month - 1, day);
    if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) return;
    this.selectedDate = date;
    this.loadSlots();
  }

  retry(): void { if (this.doctor) this.loadSlots(); else this.loadDoctor(); }

  selectSlot(slot: AvailableSlot): void {
    if (slot.status === 'FREE' && Date.parse(slot.startAt) > Date.now()) this.selectedSlot = slot;
  }

  get slotTimezoneMissing(): boolean { return !environment.useMockAppointment && !!this.selectedSlot && !this.selectedSlot.timezone; }

  continueToEligibility(): void {
    if (this.bookingUnavailable) return;
    if (!this.selectedSlot || Date.parse(this.selectedSlot.startAt) <= Date.now()) return;
    if (!environment.useMockAppointment && !this.selectedSlot.timezone) return;
    if (this.booking.pendingRequest && !this.booking.appointment) { this.router.navigate(['/booking/review']); return; }
    this.booking.selectSlot(this.selectedSlot, this.doctor?.displayName, this.specialtiesLabel() || undefined);
    this.router.navigate(['/booking/eligibility']);
  }

  changeWeek(direction: number): void {
    const next = new Date(this.selectedDate);
    next.setDate(next.getDate() + direction * 7);
    this.selectedDate = next;
    this.loadSlots();
  }

  specialtiesLabel(): string { return this.doctor?.specialties.map(specialty => specialty.name).join(' · ') ?? ''; }
}
