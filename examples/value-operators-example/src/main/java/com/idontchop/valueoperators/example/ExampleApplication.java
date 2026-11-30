package com.idontchop.valueoperators.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.idontchop.spring.data.querydsl.value.operators.experimental.EnableDataRestValueOperators;

/**
 * Example application: employees searchable with value operators, e.g. {@code /employees?salary=gte(90000)}.
 * <ul>
 * <li>{@code /employees} - plain {@code @RestController} endpoint ({@link EmployeeController})</li>
 * <li>{@code /api/employees} - Spring Data REST collection resource ({@link EmployeeRepository})</li>
 * </ul>
 */
@SpringBootApplication
@EnableDataRestValueOperators
public class ExampleApplication {

	public static void main(String[] args) {
		SpringApplication.run(ExampleApplication.class, args);
	}
}
