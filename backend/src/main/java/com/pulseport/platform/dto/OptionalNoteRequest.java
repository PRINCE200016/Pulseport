package com.pulseport.platform.dto;

import jakarta.validation.constraints.Size;

/** Optional body for actions where a note is allowed but not required (e.g. activate). */
public record OptionalNoteRequest(@Size(max = 500) String note) {}
