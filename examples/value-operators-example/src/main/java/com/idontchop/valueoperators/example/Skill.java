package com.idontchop.valueoperators.example;

import jakarta.persistence.Embeddable;

@Embeddable
public class Skill {

	private String name;

	private Integer years;

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public Integer getYears() {
		return years;
	}

	public void setYears(Integer years) {
		this.years = years;
	}
}
