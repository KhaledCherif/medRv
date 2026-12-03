export interface AvailableSlot {
  slotId: string;
  doctorId: string;
  startAt: string;
  endAt: string;
  status: 'FREE';
  timezone?: string;
}

export interface ManagedSlot {
  slotId: string;
  doctorId: string;
  startAt: string;
  endAt: string;
  status: 'FREE' | 'PENDING' | 'BOOKED';
}

export interface Schedule {
  scheduleId: string;
  doctorId: string;
  timezone: string;
  slots: ManagedSlot[];
}

export interface ScheduleInput {
  timezone: string;
  slots: Array<{ startAt: string; endAt: string }>;
}
