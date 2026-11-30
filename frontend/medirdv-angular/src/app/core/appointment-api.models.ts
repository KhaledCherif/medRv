export type AppointmentStatus = 'PENDING_CONFIRMATION' | 'CONFIRMED' | 'DECLINED' | 'CANCELLED_BY_PATIENT' | 'CANCELLED_BY_DOCTOR' | 'COMPLETED';

export interface BookingRequest {
  doctorId: string;
  slotId: string;
  eligibilityCheckId: string;
  proceedDespiteOutcome?: boolean;
}

export interface Appointment {
  appointmentId: string;
  patientId: string;
  doctorId: string;
  slotId: string;
  startAt: string;
  status: AppointmentStatus;
  requestedAt: string;
  eligibilityCheckId?: string;
  proceedDespiteOutcome?: boolean | null;
  confirmedAt?: string | null;
  completedAt?: string | null;
  cancelledAt?: string | null;
  cancellationReason?: string | null;
}

export interface AppointmentPage {
  items: Appointment[];
  page: number;
  size: number;
  totalItems: number;
}
