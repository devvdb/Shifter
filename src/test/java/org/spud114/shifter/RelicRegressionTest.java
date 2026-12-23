package org.spud114.shifter;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.*;
import org.junit.Test;
import org.spud114.shifter.story.*;

import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class RelicRegressionTest extends GameplayFixture {
    // Keep the item data independent of both manager instances.
    private final Map<NamespacedKey, Object> tags = new HashMap<>();

    private void attachMeta(ItemStack stack) {
        var data = mock(PersistentDataContainer.class);
        var meta = mock(ItemMeta.class);
        when(stack.getType()).thenReturn(Material.STICK);
        when(stack.getItemMeta()).thenReturn(meta);
        when(stack.hasItemMeta()).thenReturn(true);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        doAnswer(c -> tags.put(c.getArgument(0), c.getArgument(2))).when(data).set(any(), any(), any());
        when(data.get(any(), any())).thenAnswer(c -> tags.get(c.getArgument(0)));
        when(data.has(any(), any())).thenAnswer(c -> tags.containsKey(c.getArgument(0)));
        when(data.getOrDefault(any(), any(), any())).thenAnswer(c ->
                tags.getOrDefault(c.getArgument(0), c.getArgument(2)));
    }

    private NamespacedKey key(String name) {
        return new NamespacedKey("shifter", name);
    }

    @Test public void savedItemsActivateAndRejectImmediateReuseInBothLaterArcs() throws Exception {
        var story = mock(ShifterStoryManager.class);
        when(plugin.getStoryManager()).thenReturn(story);
        when(story.getOnlineParticipants()).thenReturn(List.of(player));
        Block air = mock(Block.class);
        when(air.isPassable()).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(air);
        bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(player));
        var click = mock(PlayerInteractEvent.class);
        when(click.getPlayer()).thenReturn(player);
        when(click.getHand()).thenReturn(EquipmentSlot.HAND);
        when(click.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        var cooldowns = RelicWeaponManager.class.getDeclaredField("cooldowns");
        cooldowns.setAccessible(true);
        var durations = Map.of("heartforge",45, "gale",14, "voidwing",40, "gravetide",35,
                "ashenstep",14, "wardensbell",30, "frostbound",45, "echoshard",30);
        for (int arc : new int[]{2, 3}) {
            config.set("story.arc.current", arc);
            for (var entry : durations.entrySet()) {
                String type = entry.getKey();
                tags.clear();
                var lifecycle = new RelicLifecycleManager(plugin);
                when(plugin.getRelicLifecycleManager()).thenReturn(lifecycle);
                ItemStack item;
                try (var stacks = mockConstruction(ItemStack.class, (stack, context) -> attachMeta(stack))) {
                    new RelicWeaponManager(plugin).giveRelic(player, type);
                    item = stacks.constructed().getFirst();
                }
                verify(inventory).addItem(item);
                assertEquals(type, tags.get(key("optional_relic_weapon")));
                assertEquals("optional_relic_" + type, tags.get(key("relic_type")));
                assertEquals((byte) 1, tags.get(key("relic")));
                assertEquals(id.toString(), tags.get(key("relic_owner")));
                var saved = Map.copyOf(tags);
                assertEquals(id, new RelicLifecycleManager(plugin).getOwner(item));
                when(inventory.getItemInMainHand()).thenReturn(item);
                var weapons = new RelicWeaponManager(plugin);
                long start = System.currentTimeMillis();
                weapons.onUse(click);
                if (type.equals("echoshard")) {
                    assertTrue(((Map<?, ?>) cooldowns.get(weapons)).isEmpty());
                    weapons.onUse(click);
                    verify(player).teleport(new Location(world, 4, 65, 8));
                }
                var timers = (Map<?, ?>) ((Map<?, ?>) cooldowns.get(weapons)).get(id);
                long expiry = (long) timers.get(type);
                long duration = entry.getValue() * 1000L;
                assertTrue(type, expiry >= start + duration && expiry <= System.currentTimeMillis() + duration);
                weapons.onUse(click);
                verify(player).sendMessage(contains("Relic ready in"));
                assertEquals(expiry, timers.get(type));
                weapons.shutdown();
                switch (type) {
                    case "heartforge" -> verify(player, times(2)).addPotionEffect(any());
                    case "gale" -> verify(player).setVelocity(any());
                    case "voidwing" -> {
                        verify(player).setFlying(true);
                        verify(player).setFlying(false);
                        verify(player).setAllowFlight(false);
                    }
                    case "gravetide" -> verify(player).sendMessage(contains("GRAVETIDE"));
                    case "ashenstep" -> verify(player).teleport(new Location(world, 4, 65, 20));
                    case "wardensbell" -> verify(player).addPotionEffect(argThat(e -> e.getDuration() == 80));
                    case "frostbound" -> verify(player).addPotionEffect(argThat(e -> e.getDuration() == 200));
                }
                assertEquals(saved, tags);
                clearInvocations(player);
            }
        }
    }

    @Test public void ownerlessDropKeepsTypeAndPickupTransfersOwnership() {
        ItemStack stack = mock(ItemStack.class);
        attachMeta(stack);
        var lifecycle = new RelicLifecycleManager(plugin);
        lifecycle.markRelic(stack, "optional_relic_gale");
        Item item = mock(Item.class);
        when(item.getItemStack()).thenReturn(stack);
        lifecycle.onDrop(new PlayerDropItemEvent(player, item));
        assertEquals(id, lifecycle.getOwner(stack));
        var next = mock(org.bukkit.entity.Player.class);
        UUID nextId = UUID.randomUUID();
        when(next.getUniqueId()).thenReturn(nextId);
        lifecycle.onPickup(new EntityPickupItemEvent(next, item, 0));
        assertEquals(nextId, lifecycle.getOwner(stack));
        assertEquals("optional_relic_gale", tags.get(key("relic_type")));
    }

    @Test public void delayedReturnOnlyReclaimsAnExistingDropForAnOnlineOwner() {
        var lifecycle = new RelicLifecycleManager(plugin);
        ItemStack stack = mock(ItemStack.class);
        attachMeta(stack);
        lifecycle.assignOwner(stack, player, "optional_relic_voidwing");
        var item = mock(Item.class);
        var dropId = UUID.randomUUID();
        when(item.getUniqueId()).thenReturn(dropId);
        when(item.getItemStack()).thenReturn(stack);
        when(item.isValid()).thenReturn(true);
        var callback = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        lifecycle.onDrop(new PlayerDropItemEvent(player, item));
        verify(scheduler).runTaskLater(eq(plugin), callback.capture(), eq(200L));
        bukkit.when(() -> Bukkit.getEntity(dropId)).thenReturn(item);
        when(player.isOnline()).thenReturn(false);
        callback.getValue().run();
        verify(item, never()).remove();
        verifyNoInteractions(inventory);
        when(player.isOnline()).thenReturn(true);
        callback.getValue().run();
        when(item.isValid()).thenReturn(false);
        callback.getValue().run();
        verify(item).remove();
        verify(inventory).addItem(stack);
        assertEquals(id, lifecycle.getOwner(stack));
    }
}
