package com.nextresultai.match.adapter.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "leagues")
class LeagueEntity {

    @Id
    private String id;
    private String name;
    private String country;

    /** For JPA only. */
    protected LeagueEntity() {
    }

    LeagueEntity(String id, String name, String country) {
        this.id = id;
        this.name = name;
        this.country = country;
    }

    String id() {
        return id;
    }

    String name() {
        return name;
    }

    String country() {
        return country;
    }
}
