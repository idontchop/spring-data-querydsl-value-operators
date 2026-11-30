package com.idontchop.valueoperators.example;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.querydsl.QuerydslPredicateExecutor;
import org.springframework.data.querydsl.binding.QuerydslBinderCustomizer;
import org.springframework.data.querydsl.binding.QuerydslBindings;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.idontchop.spring.data.querydsl.value.operators.ExpressionProviderFactory;

/**
 * Exposed by Spring Data REST at {@code /api/employees}, and used by {@link EmployeeController}.
 * <p>
 * {@link #customize} decides which query parameters are searchable and routes them through the value operators.
 * Both endpoints use these bindings.
 */
@RepositoryRestResource(path = "employees", collectionResourceRel = "employees")
public interface EmployeeRepository extends JpaRepository<Employee, Long>, QuerydslPredicateExecutor<Employee>,
		QuerydslBinderCustomizer<QEmployee> {

	@Override
	default void customize(QuerydslBindings bindings, QEmployee root) {
		bindings.bind(root.firstName).all(ExpressionProviderFactory::getPredicate);
		bindings.bind(root.lastName).all(ExpressionProviderFactory::getPredicate);
		bindings.bind(root.email).all(ExpressionProviderFactory::getPredicate);
		bindings.bind(root.status).all(ExpressionProviderFactory::getPredicate);
		bindings.bind(root.salary).all(ExpressionProviderFactory::getPredicate);
		bindings.bind(root.hiredOn).all(ExpressionProviderFactory::getPredicate);
		bindings.bind(root.department.name).all(ExpressionProviderFactory::getPredicate);
		bindings.bind(root.department.location).all(ExpressionProviderFactory::getPredicate);

		// Collection paths need an alias: ?skills.name=eq(java). Bound paths must be on an element's property;
		// any() on a List of simple values (List<String>) is not supported by Spring Data.
		bindings.bind(root.skills.any().name).as("skills.name").all(ExpressionProviderFactory::getPredicate);
		ExpressionProviderFactory.registerAlias(root.skills.any().name, "skills.name");
		bindings.bind(root.skills.any().years).as("skills.years").all(ExpressionProviderFactory::getPredicate);
		ExpressionProviderFactory.registerAlias(root.skills.any().years, "skills.years");

		// Fields not bound above keep Spring Data's default binding (plain equality, no operators).
		bindings.excluding(root.id);
	}
}
