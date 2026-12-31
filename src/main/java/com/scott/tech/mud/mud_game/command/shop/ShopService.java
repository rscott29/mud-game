package com.scott.tech.mud.mud_game.command.shop;

import com.scott.tech.mud.mud_game.model.Item;
import com.scott.tech.mud.mud_game.model.Player;
import com.scott.tech.mud.mud_game.model.Shop;
import com.scott.tech.mud.mud_game.persistence.cache.PlayerStateCache;
import com.scott.tech.mud.mud_game.persistence.service.InventoryService;
import com.scott.tech.mud.mud_game.session.GameSession;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class ShopService {

    private final InventoryService inventoryService;
    private final PlayerStateCache stateCache;

    public ShopService(InventoryService inventoryService, PlayerStateCache stateCache) {
        this.inventoryService = inventoryService;
        this.stateCache = stateCache;
    }

    public Shop getShop(GameSession session) {
        return session.currentShop();
    }

    public boolean buy(GameSession session, Shop.Listing listing) {
        Player player = session.getPlayer();
        if (listing.price() > 0 && !player.spendGold(listing.price())) return false;
        player.addToInventory(listing.item());
        inventoryService.saveInventory(player.getName().toLowerCase(Locale.ROOT), player.getInventory());
        stateCache.cache(session);
        return true;
    }

    public boolean alreadyOwns(GameSession session, Item item) {
        return session != null
                && session.getPlayer() != null
                && item != null
                && session.getPlayer().getInventory().stream().anyMatch(owned -> owned.getId().equals(item.getId()));
    }
}