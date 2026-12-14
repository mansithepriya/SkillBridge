package com.skillbridge.dao;

import com.skillbridge.model.Skill;

import java.util.List;
import java.util.Optional;

public interface SkillDao {
    List<Skill> findAll();
    Optional<Skill> findByName(String name);
    Skill createOrGet(String name, String category, String description);
}
