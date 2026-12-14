import { Component } from '@angular/core';
import { FormControl, FormGroup } from '@angular/forms';
import { Router } from '@angular/router';

@Component({
  selector: 'app-home',
  templateUrl: './home.component.html',
  styles: [`
    .confirm-note { animation: note-in 700ms cubic-bezier(0.16, 1, 0.3, 1) 300ms backwards; }
    @keyframes note-in { from { transform: translateY(14px) scale(0.97); } }
    @media (prefers-reduced-motion: reduce) { .confirm-note { animation: none; } }
  `]
})
export class HomeComponent {
  readonly search = new FormControl('', { nonNullable: true });
  /** The group's directive is what handles ngSubmit and blocks the browser's own form submission. */
  readonly searchForm = new FormGroup({ q: this.search });

  /** Ids from the seeded specialties catalog, so a shortcut lands on filtered results. */
  readonly shortcuts: ReadonlyArray<{ label: string; specialtyId: string }> = [
    { label: 'Médecine générale', specialtyId: '4d4ab929-2358-44e2-8e06-7d57c8220a16' },
    { label: 'Pédiatrie', specialtyId: '781a661f-517c-4843-9f95-972a31d9e7b8' },
    { label: 'Cardiologie', specialtyId: 'd4b81482-33f2-4ba8-a9ed-7b0b8de7a182' }
  ];

  readonly sampleSlots: ReadonlyArray<{ time: string; selected: boolean }> = [
    { time: '09:00', selected: false },
    { time: '09:30', selected: true },
    { time: '10:00', selected: false },
    { time: '10:30', selected: false }
  ];

  readonly sampleAppointments: ReadonlyArray<{ doctor: string; specialty: string; when: string; status: 'confirmed' | 'pending' | 'done' }> = [
    { doctor: 'Dr Amira Ben Salah', specialty: 'Médecine générale', when: 'Mardi 15 décembre · 09:30', status: 'confirmed' },
    { doctor: 'Dr Karim Trabelsi', specialty: 'Pédiatrie', when: 'Jeudi 17 décembre · 16:00', status: 'pending' },
    { doctor: 'Dr Leïla Gharbi', specialty: 'Dermatologie', when: 'Lundi 30 novembre · 11:00', status: 'done' }
  ];

  readonly statusLabels = { confirmed: 'Confirmé', pending: 'En attente', done: 'Terminé' } as const;

  constructor(private readonly router: Router) {}

  submitSearch(): void {
    const q = this.search.value.trim();
    void this.router.navigate(['/doctors'], { queryParams: q ? { q } : {} });
  }
}
