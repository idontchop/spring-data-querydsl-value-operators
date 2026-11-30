package com.idontchop.valueoperators.example;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

/**
 * One field per kind of path the library supports: String, Number, Enum, LocalDate, a nested object
 * ({@code department.name}) and a collection ({@code skills.name}).
 */
@Entity
public class Employee {

	@Id
	private Long id;

	private String firstName;

	private String lastName;

	private String email;

	@Enumerated(EnumType.STRING)
	private EmploymentStatus status;

	private Integer salary;

	private LocalDate hiredOn;

	@ManyToOne(fetch = FetchType.EAGER)
	@JoinColumn(name = "department_id")
	private Department department;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "employee_skill", joinColumns = @JoinColumn(name = "employee_id"))
	private List<Skill> skills = new ArrayList<>();

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getFirstName() {
		return firstName;
	}

	public void setFirstName(String firstName) {
		this.firstName = firstName;
	}

	public String getLastName() {
		return lastName;
	}

	public void setLastName(String lastName) {
		this.lastName = lastName;
	}

	public String getEmail() {
		return email;
	}

	public void setEmail(String email) {
		this.email = email;
	}

	public EmploymentStatus getStatus() {
		return status;
	}

	public void setStatus(EmploymentStatus status) {
		this.status = status;
	}

	public Integer getSalary() {
		return salary;
	}

	public void setSalary(Integer salary) {
		this.salary = salary;
	}

	public LocalDate getHiredOn() {
		return hiredOn;
	}

	public void setHiredOn(LocalDate hiredOn) {
		this.hiredOn = hiredOn;
	}

	public Department getDepartment() {
		return department;
	}

	public void setDepartment(Department department) {
		this.department = department;
	}

	public List<Skill> getSkills() {
		return skills;
	}

	public void setSkills(List<Skill> skills) {
		this.skills = skills;
	}
}
