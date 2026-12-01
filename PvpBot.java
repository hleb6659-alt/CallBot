package me.prime.callbot;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public abstract class PvpBot {

    protected enum State { FLYING, LANDING, COMBAT }

    protected final CallBotPlugin plugin;
    protected final BotManager manager;
    protected final BotType type;
    protected UUID summoner;
    protected final Random random = new Random();

    protected Mannequin entity;
    protected State state = State.FLYING;
    protected Player target;

    protected ItemStack helmet, chestplate, leggings, boots, weapon;
    protected double meleeDamage = 8.0;
    protected int fireTicks;
    protected double knockbackBonus;

    protected int age, attackCd, eatTicks, eatCd, swapTicks, strafeTimer, strafeDir = 1, stagger, idleTicks;
    protected int gapples, eapples, pearls, totemsLeft, pearlCd, strikeTicks, critWait;
    protected boolean offhandTotem;
    private boolean eatingEnchanted;

    private static final int TEMP_TICKS = 300;
    private boolean joined;
    private int trapTicks, trapCd, pillarT;
    private Location trapLast;
    private Block pillarBase;

    private final List<Vector> path = new ArrayList<>();
    private int repathCd, stuckTicks, pathHold;
    private Location lastPos;
    private boolean pathJump, pathActive;

    private EnderPearl pearl;
    private Location pearlOrigin, pearlLast;
    private boolean pearlAggressive;

    protected PvpBot(CallBotPlugin plugin, BotManager manager, BotType type, UUID summoner) {
        this.plugin = plugin;
        this.manager = manager;
        this.type = type;
        this.summoner = summoner;
        this.gapples = plugin.getConfig().getInt("gapples", 15);
        this.eapples = plugin.getConfig().getInt("enchanted-gapples", 1);
        this.pearls = plugin.getConfig().getInt("pearls", 6);
        this.totemsLeft = plugin.getConfig().getInt("totems", 1);
    }

    protected abstract boolean specialTick(double dist);

    protected double reach() {
        return plugin.getConfig().getDouble("melee-reach", 2.5);
    }

    protected double preferredRange() {
        return reach() - 0.7;
    }

    protected ItemStack offhandItem() {
        return offhandTotem ? new ItemStack(Material.TOTEM_OF_UNDYING) : null;
    }

    public List<ItemStack> loot() {
        return List.of();
    }

    protected void abortModes() {
    }

    protected void afterHit() {
    }

    public void onAttacked(EntityDamageByEntityEvent e) {
    }

    protected double speed() {
        return 0.23;
    }

    protected double strafeWeight() {
        return 0.2;
    }

    protected boolean alwaysStrafe() {
        return false;
    }

    protected boolean canMelee() {
        return true;
    }

    protected boolean busy() {
        return false;
    }

    protected void cleanup() {
    }

    public static boolean validTarget(Player p, UUID summoner) {
        if (!p.isOnline() || p.isDead() || p.getUniqueId().equals(summoner)) {
            return false;
        }
        GameMode gm = p.getGameMode();
        return gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE;
    }

    public void setOwner(UUID id) {
        summoner = id;
    }

    public UUID owner() {
        return summoner;
    }

    public UUID id() {
        return entity.getUniqueId();
    }

    public String typeId() {
        return type.id();
    }

    public String name() {
        return type.name();
    }

    public Location location() {
        return entity.getLocation();
    }

    public void swingHand() {
        entity.swingMainHand();
    }

    public boolean isAlive() {
        return entity != null && entity.isValid() && !entity.isDead();
    }

    public void kill() {
        if (isAlive()) {
            entity.setHealth(0.0);
        }
    }

    public void markHurt() {
        stagger = 6;
    }

    public void announceJoin() {
        joined = true;
        Bukkit.broadcast(Component.text(type.name() + " joined the game", NamedTextColor.YELLOW));
    }

    public void dispose() {
        cleanup();
        if (entity != null && entity.isValid()) {
            entity.remove();
        }
        if (joined) {
            joined = false;
            Bukkit.broadcast(Component.text(type.name() + " left the game", NamedTextColor.YELLOW));
        }
    }

    public void spawn(Location loc, boolean flying) {
        if (totemsLeft > 0) {
            totemsLeft--;
            offhandTotem = true;
        }
        entity = loc.getWorld().spawn(loc, Mannequin.class, m -> {
            m.setPersistent(false);
            m.customName(Component.text(type.name()));
            m.setCustomNameVisible(true);
            try {
                m.setDescription(null);
            } catch (Throwable ignored) {
            }
            try {
                ResolvableProfile cached = manager.skin(type.skin());
                m.setProfile(cached != null ? cached
                        : ResolvableProfile.resolvableProfile().name(type.skin()).build());
            } catch (Throwable t) {
                plugin.getLogger().warning("Не удалось задать скин " + type.skin() + ": " + t);
            }
            AttributeInstance hp = m.getAttribute(Attribute.MAX_HEALTH);
            if (hp != null) {
                hp.setBaseValue(20.0);
            }
            m.setHealth(20.0);
            manager.mark(m);
        });
        manager.ensureSkin(type);
        for (long delay : new long[]{5L, 40L, 120L}) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            ResolvableProfile skin = manager.skin(type.skin());
            if (isAlive() && skin != null) {
                try {
                    entity.setProfile(skin);
                } catch (Throwable ignored) {
                }
            }
        }, delay);
        }
        if (flying) {
            state = State.FLYING;
            equip(elytra());
            entity.setGliding(true);
        } else {
            state = State.COMBAT;
            equip(chestplate);
        }
    }

    protected ItemStack elytra() {
        ItemStack e = new ItemStack(Material.ELYTRA);
        e.editMeta(m -> m.setUnbreakable(true));
        return e;
    }

    protected void equip(ItemStack chest) {
        EntityEquipment eq = entity.getEquipment();
        eq.setHelmet(helmet);
        eq.setChestplate(chest);
        eq.setLeggings(leggings);
        eq.setBoots(boots);
        eq.setItemInMainHand(weapon);
        eq.setItemInOffHand(offhandItem());
    }

    protected void holdWeapon() {
        entity.getEquipment().setItemInMainHand(weapon);
    }

    public void onTotemPop() {
        offhandTotem = false;
        if (totemsLeft > 0) {
            totemsLeft--;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (isAlive()) {
                    offhandTotem = true;
                    entity.getEquipment().setItemInOffHand(new ItemStack(Material.TOTEM_OF_UNDYING));
                }
            }, 8L);
        }
    }

    public final void tick() {
        age++;
        if (!isAlive()) {
            return;
        }
        int life = plugin.getConfig().getInt("lifetime-seconds", 900) * 20;
        if (life > 0 && age > life) {
            dispose();
            return;
        }
        if (trapCd > 0) {
            trapCd--;
        }
        tickPillar();
        if (age % 10 == 1 || (target != null && !validTarget(target, summoner))) {
            retarget();
        }
        switch (state) {
            case FLYING -> fly();
            case LANDING -> land();
            case COMBAT -> combat();
        }
    }

    private void retarget() {
        target = chooseTarget();
    }

    protected Player chooseTarget() {
        Location me = entity.getLocation();
        Player best = null;
        double bestD = Double.MAX_VALUE;
        for (Player p : me.getWorld().getPlayers()) {
            if (!validTarget(p, summoner)) {
                continue;
            }
            double d = p.getLocation().distanceSquared(me);
            double range = plugin.getConfig().getDouble("enemy-range", 100);
            if (d > range * range) {
                continue;
            }
            if (p == target) {
                d *= 0.6;
            }
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    private void fly() {
        if (target == null) {
            state = State.LANDING;
            return;
        }
        Location pos = entity.getLocation();
        Location tl = target.getLocation();
        if (tl.getWorld() != pos.getWorld()) {
            target = null;
            return;
        }
        double dx = tl.getX() - pos.getX();
        double dz = tl.getZ() - pos.getZ();
        double dh = Math.hypot(dx, dz);
        if (dh < 10.0) {
            state = State.LANDING;
            return;
        }
        double speed = plugin.getConfig().getDouble("fly-speed", 0.9);
        double wantY = tl.getY() + 2 + Math.min(40, dh * 0.5);
        double vy = clamp((wantY - pos.getY()) * 0.2, -0.7, 0.5);
        Vector v = new Vector(dx / dh * speed, vy, dz / dh * speed);
        RayTraceResult hit = pos.getWorld().rayTraceBlocks(entity.getEyeLocation(),
                v.clone().normalize(), 10, FluidCollisionMode.NEVER, true);
        if (hit != null) {
            v.setY(Math.max(v.getY(), 0.6));
        }
        entity.setGliding(true);
        entity.setVelocity(v);
        lookAlong(v);
    }

    private void land() {
        Location pos = entity.getLocation();
        double ground = groundDistance(pos);
        Vector v = entity.getVelocity();
        double hx = 0, hz = 0;
        if (target != null && target.getWorld() == pos.getWorld()) {
            double dx = target.getLocation().getX() - pos.getX();
            double dz = target.getLocation().getZ() - pos.getZ();
            double dh = Math.hypot(dx, dz);
            if (dh > 1.0) {
                hx = dx / dh * 0.4;
                hz = dz / dh * 0.4;
            }
        }
        v.setX(hx).setZ(hz);
        if (ground > 3.0) {
            entity.setGliding(true);
            v.setY(-0.45);
        } else {
            entity.setGliding(false);
        }
        entity.setVelocity(v);
        if (ground > 3.0) {
            lookAlong(v);
        }
        if (entity.isOnGround() && ground < 1.5) {
            entity.setGliding(false);
            state = State.COMBAT;
            swapTicks = 8 + random.nextInt(5);
        }
    }

    private void startFlying() {
        equip(elytra());
        entity.setVelocity(new Vector(0, 0.9, 0));
        entity.setGliding(true);
        state = State.FLYING;
    }

    private void combat() {
        if (swapTicks > 0) {
            holdStill();
            if (target != null) {
                face(target.getLocation().add(0, 1.0, 0), 30f);
            }
            if (--swapTicks == 0) {
                equip(chestplate);
            }
            return;
        }
        if (target == null) {
            if (busy()) {
                abortModes();
            }
            tickPearl();
            follow();
            return;
        }
        idleTicks = 0;
        Location pos = entity.getLocation();
        Location tl = target.getLocation();
        if (tl.getWorld() != pos.getWorld()) {
            target = null;
            return;
        }
        double dist = pos.distance(tl);
        if (dist > 45 && pearl == null && !busy()) {
            startFlying();
            return;
        }
        if (strikeTicks > 0) {
            strikeTicks--;
        }
        tickPearl();
        if (specialTick(dist)) {
            return;
        }
        face(tl.clone().add(0, 1.0, 0), 35f);
        tickEating();
        decidePearl(dist);
        startEating();
        move(dist);
        melee(dist);
    }

    private void decidePearl(double dist) {
        if (!pearlReady()) {
            return;
        }
        boolean low = entity.getHealth() <= plugin.getConfig().getDouble("eat-health", 12.0);
        if (low) {
            if ((gapples > 0 || eapples > 0) && dist < 14) {
                Location esc = pickEscape();
                if (esc != null) {
                    throwPearl(esc, false);
                }
            }
        } else if (dist > 10 && dist < 28 && target.isOnGround() && random.nextDouble() < 0.006) {
            Location me = entity.getLocation();
            Location tl = target.getLocation();
            Vector back = me.toVector().subtract(tl.toVector()).setY(0);
            if (back.lengthSquared() < 1e-4) {
                return;
            }
            back.normalize().multiply(2.5);
            Location to = tl.clone().add(back);
            throwPearl(to, true);
        }
    }

    protected boolean pearlReady() {
        return pearls > 0 && pearlCd <= 0 && pearl == null && eatTicks == 0 && !busy();
    }

    protected boolean pearlInFlight() {
        return pearl != null;
    }

    protected Location pickEscape() {
        Location me = entity.getLocation();
        Location tl = target.getLocation();
        World w = me.getWorld();
        double base = Math.atan2(me.getZ() - tl.getZ(), me.getX() - tl.getX());
        for (int i = 0; i < 8; i++) {
            double ang = base + Math.toRadians(random.nextInt(121) - 60);
            double d = 5 + random.nextDouble() * 5;
            int bx = (int) Math.floor(me.getX() + Math.cos(ang) * d);
            int bz = (int) Math.floor(me.getZ() + Math.sin(ang) * d);
            if (!w.isChunkLoaded(bx >> 4, bz >> 4)) {
                continue;
            }
            int gy = w.getHighestBlockYAt(bx, bz);
            Block ground = w.getBlockAt(bx, gy, bz);
            Material gt = ground.getType();
            if (ground.isLiquid() || gt == Material.MAGMA_BLOCK || gt == Material.CACTUS) {
                continue;
            }
            if (Math.abs(gy + 1 - me.getY()) > 12) {
                continue;
            }
            return new Location(w, bx + 0.5, gy + 1.0, bz + 0.5);
        }
        return null;
    }

    protected void throwPearl(Location to, boolean aggressive) {
        Location eye = entity.getEyeLocation();
        double dx = to.getX() - eye.getX();
        double dz = to.getZ() - eye.getZ();
        double dh = Math.hypot(dx, dz);
        if (dh < 1.0) {
            return;
        }
        double pitch = pearlPitch(dh, to.getY() - eye.getY());
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        entity.setRotation(yaw, (float) -pitch);
        double a = Math.toRadians(pitch);
        Vector vel = new Vector(dx / dh * Math.cos(a), Math.sin(a), dz / dh * Math.cos(a)).multiply(1.5);
        entity.getEquipment().setItemInMainHand(new ItemStack(Material.ENDER_PEARL));
        entity.swingMainHand();
        pearl = entity.launchProjectile(EnderPearl.class, vel);
        pearlOrigin = entity.getLocation();
        pearlLast = null;
        pearlAggressive = aggressive;
        pearls--;
        pearlCd = 100 + random.nextInt(100);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (isAlive() && eatTicks == 0 && !busy()) {
                holdWeapon();
            }
        }, 4L);
    }

    private static double pearlPitch(double dh, double dy) {
        double best = 45, bestErr = Double.MAX_VALUE;
        for (double deg = 8; deg <= 70; deg += 2) {
            double a = Math.toRadians(deg);
            double vx = 1.5 * Math.cos(a), vy = 1.5 * Math.sin(a), x = 0, y = 0;
            for (int i = 0; i < 200; i++) {
                x += vx;
                y += vy;
                vx *= 0.99;
                vy = vy * 0.99 - 0.03;
                if (y <= dy && vy < 0) {
                    break;
                }
            }
            double err = Math.abs(x - dh);
            if (err < bestErr) {
                bestErr = err;
                best = deg;
            }
        }
        return best;
    }

    private void tickPearl() {
        if (pearl == null) {
            if (pearlCd > 0) {
                pearlCd--;
            }
            return;
        }
        if (!pearl.isDead()) {
            pearlLast = pearl.getLocation();
            return;
        }
        Location dest = pearlLast;
        boolean aggressive = pearlAggressive;
        pearl = null;
        if (dest != null && dest.getWorld() == entity.getWorld()
                && entity.getLocation().distance(pearlOrigin) < 4
                && dest.distance(pearlOrigin) > 3
                && dest.getY() > entity.getWorld().getMinHeight()) {
            entity.teleport(dest.clone().add(0, 0.1, 0));
            entity.getWorld().playSound(dest, "entity.enderman.teleport", SoundCategory.PLAYERS, 1f, 1f);
        }
        if (aggressive) {
            strikeTicks = 60;
        }
    }

    protected boolean strikeWindow() {
        return strikeTicks > 0;
    }

    private void startEating() {
        if (eatTicks > 0 || eatCd > 0 || pearl != null) {
            return;
        }
        double hp = entity.getHealth();
        if (eapples > 0 && hp <= plugin.getConfig().getDouble("enchanted-eat-health", 6.0)) {
            eapples--;
            eatingEnchanted = true;
        } else if (gapples > 0 && hp <= plugin.getConfig().getDouble("eat-health", 12.0)) {
            gapples--;
            eatingEnchanted = false;
        } else {
            return;
        }
        eatTicks = 32;
        entity.getEquipment().setItemInMainHand(new ItemStack(
                eatingEnchanted ? Material.ENCHANTED_GOLDEN_APPLE : Material.GOLDEN_APPLE));
    }

    private void tickEating() {
        if (eatCd > 0) {
            eatCd--;
        }
        if (eatTicks <= 0) {
            return;
        }
        eatTicks--;
        Material apple = eatingEnchanted ? Material.ENCHANTED_GOLDEN_APPLE : Material.GOLDEN_APPLE;
        if (eatTicks % 4 == 0) {
            World w = entity.getWorld();
            w.playSound(entity.getLocation(), "entity.generic.eat", SoundCategory.NEUTRAL, 1f, 1f);
            w.spawnParticle(Particle.ITEM, entity.getEyeLocation(), 6, 0.15, 0.15, 0.15, 0.03,
                    new ItemStack(apple));
        }
        if (eatTicks == 0) {
            if (eatingEnchanted) {
                entity.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 400, 1));
                entity.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 2400, 3));
                entity.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 6000, 0));
                entity.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 6000, 0));
            } else {
                entity.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 1));
                entity.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 2400, 0));
            }
            holdWeapon();
            eatCd = 10;
        }
    }

    private void move(double dist) {
        if (stagger > 0) {
            stagger--;
            return;
        }
        Location pos = entity.getLocation();
        Location tl = target.getLocation();
        Vector fwd = new Vector(tl.getX() - pos.getX(), 0, tl.getZ() - pos.getZ());
        double len = fwd.length();
        if (len < 1e-3) {
            return;
        }
        fwd.multiply(1.0 / len);
        Vector side = new Vector(-fwd.getZ(), 0, fwd.getX());
        if (--strafeTimer <= 0) {
            strafeDir = alwaysStrafe() ? (random.nextBoolean() ? 1 : -1) : random.nextInt(3) - 1;
            strafeTimer = 20 + random.nextInt(40);
        }
        double range = preferredRange();
        double f;
        if (eatTicks > 0) {
            f = -0.8;
        } else if (dist > range + 0.7) {
            f = 1.0;
        } else if (dist < range - 0.7) {
            f = -0.7;
        } else {
            f = 0.1;
        }
        Vector dir = fwd;
        pathActive = false;
        if (f > 0 && dist > reach() + 0.5) {
            dir = heading(fwd);
        }
        double strafe = pathActive ? 0.0 : strafeDir * strafeWeight();
        Vector m = dir.clone().multiply(f).add(side.clone().multiply(strafe));
        if (f < 0 && wallAhead(m)) {
            m = side.clone().multiply(strafeDir == 0 ? 1 : strafeDir);
        }
        if (m.length() > 1.0) {
            m.normalize();
        }
        m.multiply(eatTicks > 0 ? 0.18 : speed());
        m.add(manager.separation(this));
        Vector v = entity.getVelocity();
        v.setX(m.getX()).setZ(m.getZ());
        if (entity.isOnGround() && (pathJump || blocked(m))) {
            v.setY(0.42);
            pathJump = false;
        }
        if (entity.isInWater()) {
            v.setY(Math.max(v.getY(), 0.12));
        }
        entity.setVelocity(v);
        if (f > 0 && dist > reach() + 0.5) {
            watchTrap(dir, target.getLocation());
        } else {
            trapTicks = 0;
        }
    }

    protected boolean idleBehavior() {
        return false;
    }

    private void follow() {
        if (idleBehavior()) {
            return;
        }
        Player owner = Bukkit.getPlayer(summoner);
        if (owner == null || !owner.isOnline() || owner.getWorld() != entity.getWorld()) {
            holdStill();
            if (++idleTicks > plugin.getConfig().getInt("idle-despawn-seconds", 120) * 20) {
                dispose();
            }
            return;
        }
        idleTicks = 0;
        if (!entity.isOnGround()) {
            entity.setFallDistance(0f);
        }
        Location pos = entity.getLocation();
        Location ol = owner.getLocation();
        double dist = pos.distance(ol);
        if (dist > 40) {
            entity.teleport(ol.clone().add(ol.getDirection().setY(0).multiply(-3)));
            return;
        }
        face(ol.clone().add(0, 1.6, 0), 30f);
        if (dist <= 3.5) {
            holdStill();
            return;
        }
        Vector dir = new Vector(ol.getX() - pos.getX(), 0, ol.getZ() - pos.getZ());
        double len = dir.length();
        if (len > 1e-3) {
            dir.multiply(1.0 / len);
        }
        pathActive = false;
        dir = heading(dir, owner);
        double sp = dist > 10 ? 0.34 : 0.26;
        Vector v = entity.getVelocity();
        Vector sepF = manager.separation(this);
        v.setX(dir.getX() * sp + sepF.getX()).setZ(dir.getZ() * sp + sepF.getZ());
        if (entity.isOnGround() && (pathJump || blocked(dir))) {
            v.setY(0.42);
            pathJump = false;
        }
        if (entity.isInWater()) {
            v.setY(Math.max(v.getY(), 0.12));
        }
        entity.setVelocity(v);
        watchTrap(dir, ol);
    }

    private void watchTrap(Vector dir, Location goal) {
        Location now = entity.getLocation();
        if (trapLast != null && trapLast.getWorld() == now.getWorld()
                && trapLast.distanceSquared(now) < 0.01 && entity.isOnGround()) {
            trapTicks++;
        } else {
            trapTicks = 0;
        }
        trapLast = now;
        if (trapTicks >= 40 && trapCd <= 0) {
            escapeTrap(dir, goal);
            trapTicks = 25;
        }
    }

    private void escapeTrap(Vector dir, Location goal) {
        if (dir.lengthSquared() < 1e-4) {
            return;
        }
        Vector d = dir.clone().setY(0).normalize();
        Location pos = entity.getLocation();
        Block feet = pos.clone().add(d.clone().multiply(0.7)).getBlock();
        Block head = feet.getRelative(BlockFace.UP);
        boolean acted = false;
        if (manager.breakable(feet)) {
            manager.tempSet(feet, Material.AIR, TEMP_TICKS);
            acted = true;
        }
        if (manager.breakable(head)) {
            manager.tempSet(head, Material.AIR, TEMP_TICKS);
            acted = true;
        }
        if (acted) {
            entity.swingMainHand();
            trapCd = 10;
            return;
        }
        Block floor = feet.getRelative(BlockFace.DOWN);
        if (feet.isPassable() && floor.isReplaceable() && !floor.isLiquid()) {
            manager.tempSet(floor, Material.COBBLESTONE, TEMP_TICKS);
            entity.swingMainHand();
            trapCd = 10;
            return;
        }
        if (goal.getY() > pos.getY() + 1.5 && entity.isOnGround() && pillarBase == null) {
            pillarBase = pos.getBlock();
            pillarT = 0;
            Vector v = entity.getVelocity();
            v.setY(0.42);
            entity.setVelocity(v);
            trapCd = 12;
        }
    }

    private void tickPillar() {
        if (pillarBase == null) {
            return;
        }
        pillarT++;
        if (entity.getLocation().getY() >= pillarBase.getY() + 1.05 && pillarBase.isPassable()) {
            manager.tempSet(pillarBase, Material.COBBLESTONE, TEMP_TICKS);
            entity.swingMainHand();
            pillarBase = null;
        } else if (pillarT > 20) {
            pillarBase = null;
        }
    }

    protected Vector heading(Vector direct) {
        return heading(direct, target);
    }

    protected Vector heading(Vector direct, Player goal) {
        Location pos = entity.getLocation();
        if (lastPos != null && lastPos.getWorld() == pos.getWorld()
                && lastPos.distanceSquared(pos) < 0.0036 && entity.isOnGround()) {
            stuckTicks++;
        } else {
            stuckTicks = 0;
        }
        lastPos = pos;
        if (pathHold > 0) {
            pathHold--;
        }
        if (stuckTicks >= 12) {
            pathHold = 40;
            repathCd = 0;
            stuckTicks = 0;
        }
        boolean los = entity.hasLineOfSight(goal);
        if (los && pathHold <= 0) {
            path.clear();
            return direct;
        }
        if (--repathCd <= 0) {
            List<Vector> found = PathFinder.find(entity.getWorld(), pos, goal.getLocation(),
                    plugin.getConfig().getInt("path-max-nodes", 600));
            path.clear();
            path.addAll(found);
            repathCd = 15;
        }
        while (!path.isEmpty()) {
            Vector wp = path.get(0);
            if (Math.hypot(wp.getX() - pos.getX(), wp.getZ() - pos.getZ()) < 0.6
                    && Math.abs(wp.getY() - pos.getY()) < 1.3) {
                path.remove(0);
            } else {
                break;
            }
        }
        if (path.isEmpty()) {
            return direct;
        }
        Vector wp = path.get(0);
        Vector h = new Vector(wp.getX() - pos.getX(), 0, wp.getZ() - pos.getZ());
        if (h.lengthSquared() < 1e-4) {
            return direct;
        }
        pathActive = true;
        if (wp.getY() > pos.getY() + 0.6) {
            pathJump = true;
        }
        return h.normalize();
    }

    private boolean wallAhead(Vector m) {
        if (m.lengthSquared() < 1e-4) {
            return false;
        }
        Block feet = entity.getLocation().add(m.clone().normalize().multiply(0.8)).getBlock();
        return !feet.isPassable() && !feet.getRelative(BlockFace.UP).isPassable();
    }

    protected boolean blocked(Vector m) {
        if (m.lengthSquared() < 1e-4) {
            return false;
        }
        Location ahead = entity.getLocation().add(m.clone().normalize().multiply(0.7));
        Block feet = ahead.getBlock();
        return !feet.isPassable() && feet.getRelative(BlockFace.UP).isPassable()
                && feet.getRelative(0, 2, 0).isPassable();
    }

    private void melee(double dist) {
        if (attackCd > 0) {
            attackCd--;
        }
        if (!canMelee()) {
            return;
        }
        if (eatTicks > 0 || attackCd > 0 || dist > reach()) {
            critWait = 0;
            return;
        }
        if (!entity.hasLineOfSight(target)) {
            return;
        }
        boolean falling = !entity.isOnGround() && entity.getVelocity().getY() < -0.08;
        if (!falling && !entity.isInWater() && critWait < 24) {
            critWait++;
            if (entity.isOnGround()) {
                Vector jump = entity.getVelocity();
                jump.setY(0.42);
                entity.setVelocity(jump);
            }
            return;
        }
        critWait = 0;
        attackCd = 11 + random.nextInt(6);
        entity.swingMainHand();
        if (random.nextInt(100) < 10) {
            return;
        }
        double dmg = falling ? meleeDamage * 1.5 : meleeDamage;
        boolean wasBlocking = target.isBlocking();
        double hpBefore = target.getHealth() + target.getAbsorptionAmount();
        Vector prev = target.getVelocity();
        manager.markVictim(target, this);
        target.damage(dmg, entity);
        boolean blocked = wasBlocking && target.getHealth() + target.getAbsorptionAmount() >= hpBefore;
        if (blocked) {
            target.setVelocity(prev);
            afterHit();
            return;
        }
        if (fireTicks > 0) {
            target.setFireTicks(Math.max(target.getFireTicks(), fireTicks));
        }
        if (knockbackBonus > 0) {
            Vector kb = target.getLocation().toVector().subtract(entity.getLocation().toVector()).setY(0);
            if (kb.lengthSquared() > 1e-4) {
                kb.normalize().multiply(knockbackBonus).setY(0.1);
                target.setVelocity(target.getVelocity().add(kb));
            }
        }
        afterHit();
    }

    protected void holdStill() {
        if (stagger > 0) {
            stagger--;
            return;
        }
        Vector v = entity.getVelocity();
        Vector sep = manager.separation(this);
        v.setX(sep.getX()).setZ(sep.getZ());
        entity.setVelocity(v);
    }

    protected void face(Location at, float maxTurn) {
        Location eye = entity.getEyeLocation();
        double dx = at.getX() - eye.getX();
        double dy = at.getY() - eye.getY();
        double dz = at.getZ() - eye.getZ();
        float wantYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float wantPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        Location cur = entity.getLocation();
        float yaw = cur.getYaw();
        float pitch = cur.getPitch();
        yaw += (float) clamp(wrap(wantYaw - yaw), -maxTurn, maxTurn);
        pitch += (float) clamp(wantPitch - pitch, -maxTurn, maxTurn);
        entity.setRotation(yaw, pitch);
    }

    protected void lookAlong(Vector v) {
        double h = Math.hypot(v.getX(), v.getZ());
        float yaw = (float) Math.toDegrees(Math.atan2(-v.getX(), v.getZ()));
        float pitch = (float) -Math.toDegrees(Math.atan2(v.getY(), h));
        entity.setRotation(yaw, pitch);
    }

    protected double groundDistance(Location pos) {
        RayTraceResult r = pos.getWorld().rayTraceBlocks(pos, new Vector(0, -1, 0), 64,
                FluidCollisionMode.NEVER, true);
        return r == null ? 64 : pos.getY() - r.getHitPosition().getY();
    }

    protected static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float wrap(float a) {
        a %= 360f;
        if (a > 180f) {
            a -= 360f;
        }
        if (a < -180f) {
            a += 360f;
        }
        return a;
    }
}
