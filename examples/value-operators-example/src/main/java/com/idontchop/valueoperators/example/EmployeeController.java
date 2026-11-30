package com.idontchop.valueoperators.example;

import org.springframework.data.domain.Pageable;
import org.springframework.data.querydsl.binding.QuerydslPredicate;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.querydsl.core.types.Predicate;

/**
 * A plain controller endpoint with value operators, e.g. {@code GET /employees?lastName=ci(startsWith(sm))}.
 */
@RestController
@RequestMapping("/employees")
class EmployeeController {

	private final EmployeeRepository employees;

	EmployeeController(EmployeeRepository employees) {
		this.employees = employees;
	}

	@GetMapping
	PagedModel<Employee> search(@QuerydslPredicate(root = Employee.class) Predicate predicate, Pageable pageable) {
		return new PagedModel<>(employees.findAll(predicate, pageable));
	}
}
