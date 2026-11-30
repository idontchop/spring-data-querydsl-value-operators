package com.idontchop.valueoperators.example;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.data.querydsl.binding.QuerydslBindingsFactory;

import com.idontchop.spring.data.querydsl.value.operators.experimental.QuerydslPredicateArgumentResolverBeanPostProcessor;

/**
 * Lets {@code @QuerydslPredicate} controller endpoints pass raw request strings to the value operators, so
 * non-String fields accept operators such as {@code salary=gt(100000)} or {@code hiredOn=lt(2020-01-01)}.
 * Without it, Spring converts every value to the field type first, and the operator text fails conversion.
 * <p>
 * Only the types listed here are still converted by Spring (Boolean has no value-operator provider).
 */
@Configuration
class ValueOperatorsConfig {

	@Bean
	static QuerydslPredicateArgumentResolverBeanPostProcessor querydslPredicateArgumentResolverBeanPostProcessor(
			QuerydslBindingsFactory querydslBindingsFactory) {
		return new QuerydslPredicateArgumentResolverBeanPostProcessor(querydslBindingsFactory,
				new DefaultConversionService(), new Class<?>[] { Boolean.class, boolean.class });
	}
}
