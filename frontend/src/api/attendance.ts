import type { Schemas } from './http';

// Punch in/out and attendance KPIs (M7.13). The API leaves null fields out: a missing visit means
// not inside, a missing reason means punch in is allowed, a missing checkOutAt means still open.
export type PunchVisit = Schemas['AttendanceDto'];
export type CurrentAttendance = Schemas['MemberPunchStateDto'];
export type PunchBlockReason = NonNullable<CurrentAttendance['reason']>;
export type AttendanceSummary = Schemas['AttendanceSummaryDto'];
export type NotComingMember = Schemas['NotComingMemberDto'];

/** A visit stays "inside" for this long without a punch-out (user decision). */
export const AUTO_OUT_MINUTES = 180;

/** Whole minutes from an ISO time to now, never negative. */
export const minutesSince = (iso: string | undefined, now = Date.now()) =>
  iso ? Math.max(0, Math.floor((now - new Date(iso).getTime()) / 60000)) : 0;
