package com.example.campusmarket.listing;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "categories")
public class Category {
    @Id
    private Short id;
    private String slug;
    private String name;

    protected Category() {}

    public String getSlug() {
        return slug;
    }

    public String getName() {
        return name;
    }
}
