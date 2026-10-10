package com.pulseport.audit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a state-changing administrative method for auditing (BR-20). After the method returns
 * normally, {@link AuditAspect} writes one audit row in the same transaction. Nothing is written
 * when the method throws.
 *
 * <p>{@link #targetId()}, {@link #gymId()} and {@link #details()} are SpEL expressions evaluated
 * against the method parameters (by name, e.g. {@code #planId}) and the return value
 * ({@code #result}). Example:</p>
 * <pre>{@code
 * @Audited(action = "PLAN_UPDATED", targetType = "SUBSCRIPTION_PLAN", targetId = "#id",
 *          details = "{name: #request.name}")
 * }</pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Audited {

    /** Audit action code, e.g. PLAN_CREATED, MEMBERS_IMPORTED (max 40 characters). */
    String action();

    String targetType() default "";

    /** SpEL resolving to the target id (a Number). */
    String targetId() default "";

    /** SpEL resolving to the gym id (a Number); empty for platform-level actions. */
    String gymId() default "";

    /** SpEL resolving to a Map of extra context, e.g. {@code {reason: #reason}}. */
    String details() default "";
}
