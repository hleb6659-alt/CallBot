package me.prime.callbot;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.MusicInstrument;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.MusicInstrumentMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class NullSystem implements Listener {

    private static final int[] COUNTS = {1, 3, 5, 10, 15, 25, 50, 75, 100, 250, 500};
    private static final int[] COUNT_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22};
    private static final int MAIN = 0;
    private static final int COUNT = 1;

    private static final class MenuHolder implements InventoryHolder {
        final int kind;
        Inventory inv;

        MenuHolder(int kind) {
            this.kind = kind;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final CallBotPlugin plugin;
    private final BotManager manager;
    private final Random random = new Random();
    private final NamespacedKey totemKey;
    private final NamespacedKey kindKey;
    private final NamespacedKey ownerKey;
    private final NamespacedKey genKey;
    private final NamespacedKey countKey;
    private final Map<UUID, Integer> generation = new HashMap<>();
    private final Map<UUID, UUID> droppedBy = new HashMap<>();

    public NullSystem(CallBotPlugin plugin, BotManager manager) {
        this.plugin = plugin;
        this.manager = manager;
        this.totemKey = new NamespacedKey(plugin, "null_totem");
        this.kindKey = new NamespacedKey(plugin, "null_kind");
        this.ownerKey = new NamespacedKey(plugin, "null_owner");
        this.genKey = new NamespacedKey(plugin, "null_gen");
        this.countKey = new NamespacedKey(plugin, "null_count");
    }

    public ItemStack totem() {
        ItemStack t = new ItemStack(Material.TOTEM_OF_UNDYING);
        t.addUnsafeEnchantment(Enchantment.VANISHING_CURSE, 1);
        t.editMeta(m -> {
            m.displayName(Component.text("Totem of NULL").decoration(TextDecoration.ITALIC, false));
            m.getPersistentDataContainer().set(totemKey, PersistentDataType.BYTE, (byte) 1);
        });
        return t;
    }

    private boolean isTotem(ItemStack it) {
        return it != null && it.getType() == Material.TOTEM_OF_UNDYING && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(totemKey, PersistentDataType.BYTE);
    }

    private Component yellow(String text) {
        return Component.text(text, NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false);
    }

    private int gen(UUID owner) {
        return generation.getOrDefault(owner, 0);
    }

    private ItemStack cannonRod(Player p, int count) {
        ItemStack rod = new ItemStack(Material.FISHING_ROD);
        rod.editMeta(Damageable.class, m -> {
            m.displayName(yellow("Orbital pearl cannon " + count));
            m.setMaxDamage(1);
            m.setDamage(0);
            tag(m.getPersistentDataContainer(), "cannon", p.getUniqueId());
            m.getPersistentDataContainer().set(countKey, PersistentDataType.INTEGER, count);
        });
        return rod;
    }

    private ItemStack portalRod(Player p) {
        ItemStack rod = new ItemStack(Material.FISHING_ROD);
        rod.editMeta(Damageable.class, m -> {
            m.displayName(yellow("Portal"));
            m.setMaxDamage(1);
            m.setDamage(0);
            tag(m.getPersistentDataContainer(), "portal", p.getUniqueId());
        });
        return rod;
    }

    private ItemStack signalHorn(Player p) {
        ItemStack horn = new ItemStack(Material.GOAT_HORN);
        horn.editMeta(MusicInstrumentMeta.class, m -> {
            MusicInstrument call = Registry.INSTRUMENT.get(NamespacedKey.minecraft("call_goat_horn"));
            if (call != null) {
                m.setInstrument(call);
            }
            m.displayName(yellow("Call"));
            tag(m.getPersistentDataContainer(), "signal", p.getUniqueId());
        });
        return horn;
    }

    private void tag(org.bukkit.persistence.PersistentDataContainer pdc, String kind, UUID owner) {
        pdc.set(kindKey, PersistentDataType.STRING, kind);
        pdc.set(ownerKey, PersistentDataType.STRING, owner.toString());
        pdc.set(genKey, PersistentDataType.INTEGER, gen(owner));
    }

    private String kindOf(ItemStack it) {
        if (it == null || !it.hasItemMeta()) {
            return null;
        }
        return it.getItemMeta().getPersistentDataContainer().get(kindKey, PersistentDataType.STRING);
    }

    private boolean valid(ItemStack it, Player p) {
        var pdc = it.getItemMeta().getPersistentDataContainer();
        String owner = pdc.get(ownerKey, PersistentDataType.STRING);
        Integer g = pdc.get(genKey, PersistentDataType.INTEGER);
        return owner != null && g != null && owner.equals(p.getUniqueId().toString()) && g == gen(p.getUniqueId());
    }

    private ItemStack button(Material m, String name, int amount) {
        ItemStack it = new ItemStack(m, amount);
        it.editMeta(meta -> meta.displayName(yellow(name)));
        return it;
    }

    private void give(Player p, ItemStack item) {
        for (ItemStack rest : p.getInventory().addItem(item).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), rest);
        }
    }

    private void openMain(Player p) {
        MenuHolder h = new MenuHolder(MAIN);
        Inventory inv = Bukkit.createInventory(h, 27, Component.text("NULL"));
        h.inv = inv;
        inv.setItem(11, button(Material.FISHING_ROD, "Orbital pearl cannon", 1));
        inv.setItem(13, button(Material.GOAT_HORN, "Give a signal", 1));
        inv.setItem(15, button(Material.ENDER_EYE, "Portal", 1));
        p.openInventory(inv);
    }

    private void openCounts(Player p) {
        MenuHolder h = new MenuHolder(COUNT);
        Inventory inv = Bukkit.createInventory(h, 36, Component.text("Orbital pearl cannon"));
        h.inv = inv;
        for (int i = 0; i < COUNTS.length; i++) {
            int n = COUNTS[i];
            inv.setItem(COUNT_SLOTS[i], button(Material.ENDER_PEARL, n + (n == 1 ? " null" : " nulls"), Math.min(n, 64)));
        }
        p.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof MenuHolder h)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) {
            return;
        }
        int slot = e.getSlot();
        if (h.kind == MAIN) {
            if (slot == 11) {
                Bukkit.getScheduler().runTask(plugin, () -> openCounts(p));
            } else if (slot == 13) {
                give(p, signalHorn(p));
                p.closeInventory();
            } else if (slot == 15) {
                give(p, portalRod(p));
                p.closeInventory();
            }
        } else {
            for (int i = 0; i < COUNT_SLOTS.length; i++) {
                if (COUNT_SLOTS[i] == slot) {
                    give(p, cannonRod(p, COUNTS[i]));
                    p.closeInventory();
                    return;
                }
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof MenuHolder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (e.getHand() != EquipmentSlot.HAND) {
            return;
        }
        ItemStack item = e.getItem();
        if (item == null) {
            return;
        }
        Player p = e.getPlayer();
        if (isTotem(item)) {
            if (a == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null
                    && e.getClickedBlock().getType().isInteractable() && !p.isSneaking()) {
                return;
            }
            openMain(p);
            return;
        }
        String kind = kindOf(item);
        if (kind == null || !valid(item, p)) {
            return;
        }
        if (kind.equals("signal")) {
            signal(p);
            Bukkit.getScheduler().runTaskLater(plugin, () -> p.setCooldown(Material.GOAT_HORN, 0), 2L);
            return;
        }
        e.setUseItemInHand(Event.Result.DENY);
        e.setCancelled(true);
        if (kind.equals("cannon")) {
            Integer count = item.getItemMeta().getPersistentDataContainer().get(countKey, PersistentDataType.INTEGER);
            consume(p);
            fireCannon(p, count == null ? 1 : count);
        } else if (kind.equals("portal")) {
            consume(p);
            usePortal(p);
        }
    }

    private void consume(Player p) {
        p.getInventory().setItemInMainHand(null);
        p.getWorld().playSound(p.getLocation(), "entity.item.break", SoundCategory.PLAYERS, 1f, 1f);
        p.getWorld().playSound(p.getLocation(), "item.break", SoundCategory.PLAYERS, 1f, 1f);
    }

    private void usePortal(Player p) {
        World from = p.getWorld();
        Location dest = null;
        if (from.getEnvironment() == World.Environment.THE_END) {
            dest = p.getRespawnLocation();
            if (dest == null) {
                dest = Bukkit.getWorlds().get(0).getSpawnLocation();
            }
        } else {
            for (World w : Bukkit.getWorlds()) {
                if (w.getEnvironment() == World.Environment.THE_END) {
                    dest = w.getSpawnLocation();
                    break;
                }
            }
        }
        if (dest == null) {
            p.sendActionBar(Component.text("Мир Энда не найден", NamedTextColor.RED));
            return;
        }
        p.teleport(dest);
        p.getWorld().playSound(p.getLocation(), "entity.enderman.teleport", SoundCategory.PLAYERS, 1f, 1f);
    }

    private void signal(Player p) {
        List<NullBot> mine = manager.nulls(p.getUniqueId());
        boolean anyVisible = false;
        for (NullBot b : mine) {
            if (!b.isCloaked()) {
                anyVisible = true;
                break;
            }
        }
        for (NullBot b : mine) {
            if (anyVisible) {
                b.cloak(p);
            } else {
                b.uncloak();
            }
        }
    }

    private void fireCannon(Player p, int count) {
        int max = plugin.getConfig().getInt("bots.null.max-alive", 500);
        int n = Math.min(count, Math.max(0, max - manager.countNulls()));
        if (n <= 0) {
            p.sendActionBar(Component.text("Лимит нуллов достигнут", NamedTextColor.RED));
            return;
        }
        Location center = p.getLocation();
        UUID owner = p.getUniqueId();
        Set<String> used = new HashSet<>();
        int[] spawned = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            for (int i = 0; i < 4 && spawned[0] < n; i++) {
                spawned[0]++;
                launchOne(owner, center, used);
            }
            if (spawned[0] >= n) {
                task.cancel();
            }
        }, 0L, 1L);
    }

    private Location ground(Location l) {
        World w = l.getWorld();
        int bx = l.getBlockX();
        int bz = l.getBlockZ();
        for (int dy = 8; dy >= -10; dy--) {
            Block b = w.getBlockAt(bx, l.getBlockY() + dy, bz);
            if (b.isPassable() && !b.isLiquid() && b.getRelative(BlockFace.UP).isPassable()
                    && !b.getRelative(BlockFace.DOWN).isPassable()) {
                return new Location(w, bx + 0.5, b.getY(), bz + 0.5);
            }
        }
        return l.clone();
    }

    private void launchOne(UUID owner, Location center, Set<String> used) {
        double ang = random.nextDouble() * Math.PI * 2;
        double r = 3 + random.nextDouble() * 17;
        Location land = ground(center.clone().add(Math.cos(ang) * r, 0, Math.sin(ang) * r));
        World w = land.getWorld();
        EnderPearl pearl = w.spawn(land.clone().add(0, 14, 0), EnderPearl.class);
        pearl.setVelocity(new Vector(0, -0.9, 0));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pearl.remove();
            spawnNull(owner, land, used);
        }, 12L);
    }

    private void spawnNull(UUID owner, Location at, Set<String> used) {
        NullBot b = null;
        try {
            String name = NameGen.randomLetters(random, 10, used);
            b = new NullBot(plugin, manager, new BotType("null", name, manager.nullSkin(), 0, null), owner);
            b.spawn(at, false);
            if (b.isAlive()) {
                manager.registerQuiet(b);
                at.getWorld().spawnParticle(org.bukkit.Particle.PORTAL, at.clone().add(0, 1, 0), 30, 0.3, 0.7, 0.3, 0.2);
                at.getWorld().playSound(at, "entity.enderman.teleport", SoundCategory.HOSTILE, 1f, 1f);
            }
        } catch (Throwable t) {
            plugin.getLogger().severe("Не удалось создать нулла: " + t);
            if (b != null) {
                try {
                    b.dispose();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    @EventHandler
    public void onChat(AsyncChatEvent e) {
        String text = PlainTextComponentSerializer.plainText().serialize(e.message());
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> handleChat(p, text));
    }

    private void handleChat(Player p, String text) {
        List<NullBot> mine = manager.nulls(p.getUniqueId());
        if (mine.isEmpty()) {
            return;
        }
        String t = text.trim();
        String low = t.toLowerCase(Locale.ROOT);
        if (low.equals("stop")) {
            for (NullBot b : mine) {
                b.cmdStop();
            }
        } else if (low.equals("aggressive")) {
            for (NullBot b : mine) {
                b.cmdAggressive();
            }
        } else if (low.equals("defend me")) {
            for (NullBot b : mine) {
                b.cmdDefend();
            }
        } else if (low.startsWith("ban ")) {
            String nick = t.substring(4).replace("\"", "").trim();
            UUID id = null;
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (o.getName().equalsIgnoreCase(nick)) {
                    id = o.getUniqueId();
                    break;
                }
            }
            if (id != null && !id.equals(p.getUniqueId())) {
                for (NullBot b : mine) {
                    b.cmdBan(id);
                }
            }
        }
    }

    private Player attackerOf(org.bukkit.entity.Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) {
            return p;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = attackerOf(e.getDamager());
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        for (NullBot b : manager.nulls(victim.getUniqueId())) {
            b.focusOn(attacker.getUniqueId());
        }
        for (NullBot b : manager.nulls(attacker.getUniqueId())) {
            b.focusOn(victim.getUniqueId());
        }
    }

    @EventHandler
    public void onResurrect(EntityResurrectEvent e) {
        if (e.isCancelled() || !(e.getEntity() instanceof Player p)) {
            return;
        }
        ItemStack main = p.getInventory().getItemInMainHand();
        ItemStack off = p.getInventory().getItemInOffHand();
        ItemStack used = main.getType() == Material.TOTEM_OF_UNDYING ? main : off;
        if (!isTotem(used)) {
            return;
        }
        UUID id = p.getUniqueId();
        for (NullBot b : manager.nulls(id)) {
            b.kill();
        }
        generation.merge(id, 1, Integer::sum);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isTotem(e.getItemDrop().getItemStack())) {
            droppedBy.put(e.getItemDrop().getUniqueId(), e.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p)) {
            return;
        }
        UUID from = droppedBy.remove(e.getItem().getUniqueId());
        if (from == null || from.equals(p.getUniqueId())) {
            return;
        }
        for (NullBot b : manager.nulls(from)) {
            b.setOwner(p.getUniqueId());
            b.cmdStop();
        }
    }
}
