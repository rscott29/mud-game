package com.scott.tech.mud.mud_game.persistence.repository;

import com.scott.tech.mud.mud_game.persistence.entity.PlayerProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;


/**
 * Spring Data repository for {@link PlayerProfileEntity}.
 */

public interface PlayerProfileRepository extends JpaRepository<PlayerProfileEntity, String> {
}
