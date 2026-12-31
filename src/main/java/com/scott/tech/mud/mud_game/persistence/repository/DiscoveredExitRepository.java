package com.scott.tech.mud.mud_game.persistence.repository;

import com.scott.tech.mud.mud_game.persistence.entity.DiscoveredExitEntity;
import org.springframework.data.jpa.repository.JpaRepository;


import java.util.List;


public interface DiscoveredExitRepository
        extends JpaRepository<DiscoveredExitEntity, DiscoveredExitEntity.Key> {

    List<DiscoveredExitEntity> findAllByUsername(String username);
}
