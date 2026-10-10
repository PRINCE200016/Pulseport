package com.pulseport.audit;

import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.SimpleEvaluationContext;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Writes the audit row for {@link Audited} methods.
 *
 * <p>Ordered after the transaction advice ({@link #ORDER} has lower precedence than
 * {@link #TRANSACTION_ORDER}), so it runs inside the audited method's transaction and the audit
 * row commits or rolls back together with the change.</p>
 */
@Aspect
@Component
@Order(AuditAspect.ORDER)
@RequiredArgsConstructor
public class AuditAspect {

    /** Order of the transaction advice; applied in TenantTransactionConfig. */
    public static final int TRANSACTION_ORDER = Ordered.LOWEST_PRECEDENCE - 10;
    public static final int ORDER = Ordered.LOWEST_PRECEDENCE;

    private static final ExpressionParser PARSER = new SpelExpressionParser();

    private final AuditService auditService;

    @Around("@annotation(audited)")
    public Object audit(ProceedingJoinPoint joinPoint, Audited audited) throws Throwable {
        Object result = joinPoint.proceed();

        EvaluationContext context = evaluationContext(joinPoint, result);
        auditService.record(
                audited.action(),
                audited.targetType().isBlank() ? null : audited.targetType(),
                asLong(evaluate(audited.targetId(), context)),
                asLong(evaluate(audited.gymId(), context)),
                asDetails(evaluate(audited.details(), context)));
        return result;
    }

    private static EvaluationContext evaluationContext(ProceedingJoinPoint joinPoint, Object result) {
        // Read-only data-binding context: expressions can read properties, not reach arbitrary types.
        SimpleEvaluationContext context = SimpleEvaluationContext.forReadOnlyDataBinding()
                .withInstanceMethods()
                .build();
        String[] names = ((MethodSignature) joinPoint.getSignature()).getParameterNames();
        Object[] args = joinPoint.getArgs();
        for (int i = 0; i < args.length; i++) {
            context.setVariable(names[i], args[i]);
        }
        context.setVariable("result", result);
        return context;
    }

    private static Object evaluate(String expression, EvaluationContext context) {
        if (expression == null || expression.isBlank()) {
            return null;
        }
        return PARSER.parseExpression(expression).getValue(context);
    }

    private static Long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private static Map<String, Object> asDetails(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> details = new LinkedHashMap<>();
            map.forEach((k, v) -> details.put(String.valueOf(k), v));
            return details;
        }
        return null;
    }
}
