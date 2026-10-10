package com.pulseport.jobs;

/** Outcome of a scheduled job run. A PARTIAL_FAILURE run may be retried on the same day. */
public enum JobRunStatus {
    RUNNING,
    SUCCESS,
    PARTIAL_FAILURE
}
