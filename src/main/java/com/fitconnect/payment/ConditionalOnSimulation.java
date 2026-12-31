package com.fitconnect.payment;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks what exists only while payments are simulated. With a Razorpay key set, it is not there at all. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnExpression("'${app.razorpay.key-id:}' == ''")
public @interface ConditionalOnSimulation {
}
