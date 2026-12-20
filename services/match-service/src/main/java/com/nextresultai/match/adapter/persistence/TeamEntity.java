package com.nextresultai.match.adapter.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "teams")
class TeamEntity {

    @Id
    private String id;
    private String name;

    /** For JPA only. */
    protected TeamEntity() {
    }

    TeamEntity(String id, String name) {
        this.id = id;
        this.name = name;
    }

    String id() {
        return id;
    }

    String name() {
        return name;
    }
}
