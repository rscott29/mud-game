package com.scott.tech.mud.mud_game.persistence.repository;

import com.scott.tech.mud.mud_game.persistence.entity.NpcPositionEntity;
import org.springframework.data.jpa.repository.JpaRepository;


/**
 * Spring Data repository for {@link NpcPositionEntity}.
 */

public interface NpcPositionRepository extends JpaRepository<NpcPositionEntity, String> {
}
