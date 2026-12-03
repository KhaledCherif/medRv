import { Injectable } from '@angular/core';
import { Appointment } from './appointment-api.models';

export interface DoctorDecision {
  appointment: Appointment;
  doctorId: string;
  action: 'confirm' | 'decline';
  reason: string;
  key: string;
  inFlight: boolean;
  uncertain: boolean;
}

@Injectable({ providedIn: 'root' })
export class DoctorDecisionService {
  attempt?: DoctorDecision;
}
