package me.prime.callbot;

import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.block.Banner;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.UUID;

public final class NullBot extends PvpBot {

    private final ItemStack shield;
    private UUID banned, focus;
    private boolean defend, cloaked, returning, shieldCycle, aggressive;
    private int milkTicks, wanderT, hits, shieldDisabled, nextShield = 3;
    private int stripT = -1, dressT = -1;
    private Location signalSpot;
    private Vector wanderDir = new Vector(0, 0, 0);

    public NullBot(CallBotPlugin plugin, BotManager manager, BotType type, UUID owner) {
        super(plugin, manager, type, owner);
        helmet = armor(Material.NETHERITE_HELMET);
        chestplate = armor(Material.NETHERITE_CHESTPLATE);
        leggings = armor(Material.NETHERITE_LEGGINGS);
        boots = armor(Material.NETHERITE_BOOTS);

        ItemStack sword = new ItemStack(Material.NETHERITE_SWORD);
        sword.addUnsafeEnchantment(Enchantment.SHARPNESS, 3);
        sword.editMeta(m -> m.setUnbreakable(true));
        weapon = sword;
        meleeDamage = 8.0 + 0.5 * 3 + 0.5;

        gapples = 10;
        eapples = 0;
        pearls = 0;
        totemsLeft = 0;
        shield = bannerShield();
    }

    private static ItemStack armor(Material material) {
        ItemStack it = new ItemStack(material);
        it.addUnsafeEnchantment(Enchantment.PROTECTION, 2);
        it.editMeta(ArmorMeta.class, meta -> {
            meta.setUnbreakable(true);
            meta.setTrim(new ArmorTrim(TrimMaterial.NETHERITE, TrimPattern.FLOW));
        });
        return it;
    }

    private static ItemStack bannerShield() {
        ItemStack sh = new ItemStack(Material.SHIELD);
        try {
            sh.editMeta(BlockStateMeta.class, m -> {
                Banner b = (Banner) m.getBlockState();
                b.setBaseColor(DyeColor.WHITE);
                b.addPattern(new Pattern(DyeColor.BLACK, PatternType.STRIPE_CENTER));
                b.addPattern(new Pattern(DyeColor.LIGHT_GRAY, PatternType.BRICKS));
                b.addPattern(new Pattern(DyeColor.BLACK, PatternType.STRIPE_DOWNRIGHT));
                b.addPattern(new Pattern(DyeColor.BLACK, PatternType.GRADIENT_UP));
                b.addPattern(new Pattern(DyeColor.BLACK, PatternType.RHOMBUS));
                b.addPattern(new Pattern(DyeColor.BLACK, PatternType.GRADIENT));
                b.addPattern(new Pattern(DyeColor.BLACK, PatternType.BORDER));
                b.addPattern(new Pattern(DyeColor.WHITE, PatternType.CIRCLE));
                m.setBlockState(b);
            });
        } catch (Throwable ignored) {
        }
        return sh;
    }

    public boolean isCloaked() {
        return cloaked;
    }

    public void cmdBan(UUID id) {
        banned = id;
        focus = null;
        aggressive = false;
    }

    public void cmdDefend() {
        defend = true;
        banned = null;
        aggressive = false;
    }

    public void cmdAggressive() {
        aggressive = true;
        banned = null;
        focus = null;
        defend = false;
    }

    public void cmdStop() {
        banned = null;
        focus = null;
        defend = false;
        aggressive = false;
    }

    public void focusOn(UUID id) {
        if (defend && banned == null) {
            focus = id;
        }
    }

    @Override
    protected Player chooseTarget() {
        if (cloaked) {
            return null;
        }
        if (aggressive) {
            double range = plugin.getConfig().getDouble("bots.null.enemy-range", 100);
            Player best = null;
            double bestD = range * range;
            for (Player p : entity.getWorld().getPlayers()) {
                GameMode gm = p.getGameMode();
                if (!p.isOnline() || p.isDead() || (gm != GameMode.SURVIVAL && gm != GameMode.ADVENTURE)) {
                    continue;
                }
                double d = p.getLocation().distanceSquared(entity.getLocation());
                if (d < bestD) {
                    bestD = d;
                    best = p;
                }
            }
            return best;
        }
        Player t = null;
        if (banned != null) {
            t = Bukkit.getPlayer(banned);
        } else if (defend && focus != null) {
            t = Bukkit.getPlayer(focus);
        }
        if (t == null || t.getWorld() != entity.getWorld() || !validTarget(t, summoner)) {
            return null;
        }
        double range = plugin.getConfig().getDouble("bots.null.enemy-range", 100);
        return t.getLocation().distanceSquared(entity.getLocation()) <= range * range ? t : null;
    }

    @Override
    protected ItemStack offhandItem() {
        return cloaked ? null : shield.clone();
    }

    private boolean shielding() {
        return !cloaked && shieldCycle && shieldDisabled <= 0 && attackCd > 1 && eatTicks == 0;
    }

    private void syncShield() {
        boolean want = shielding();
        boolean up = entity.isHandRaised();
        if (want && !up) {
            entity.startUsingItem(EquipmentSlot.OFF_HAND);
        } else if (!want && up) {
            entity.clearActiveItem();
        }
    }

    @Override
    protected void afterHit() {
        hits++;
        if (hits >= nextShield) {
            shieldCycle = true;
            hits = 0;
            nextShield = 3 + random.nextInt(2);
        } else {
            shieldCycle = false;
        }
    }

    @Override
    protected boolean specialTick(double dist) {
        tickOutfit();
        if (shieldDisabled > 0) {
            shieldDisabled--;
        }
        syncShield();
        return false;
    }

    @Override
    public void onAttacked(EntityDamageByEntityEvent e) {
        if (!shielding()) {
            return;
        }
        DamageCause cause = e.getCause();
        if (cause != DamageCause.ENTITY_ATTACK && cause != DamageCause.ENTITY_SWEEP_ATTACK
                && cause != DamageCause.PROJECTILE) {
            return;
        }
        Entity damager = e.getDamager();
        Vector toAttacker = damager.getLocation().toVector().subtract(entity.getLocation().toVector()).setY(0);
        Vector facing = entity.getLocation().getDirection().setY(0);
        if (toAttacker.lengthSquared() < 1e-4 || facing.lengthSquared() < 1e-4) {
            return;
        }
        if (toAttacker.normalize().dot(facing.normalize()) <= 0) {
            return;
        }
        e.setCancelled(true);
        entity.getWorld().playSound(entity.getLocation(), "item.shield.block", SoundCategory.PLAYERS, 1f, 1f);
        if (damager instanceof Player pl && pl.getInventory().getItemInMainHand().getType().name().endsWith("_AXE")) {
            shieldDisabled = 100;
        }
    }

    public void cloak(Player owner) {
        if (cloaked) {
            return;
        }
        cloaked = true;
        entity.swingMainHand();
        entity.launchProjectile(ThrownPotion.class, new Vector(0, -0.5, 0));
        stripT = 0;
        dressT = -1;
        if (entity.isHandRaised()) {
            entity.clearActiveItem();
        }
        double ang = random.nextDouble() * Math.PI * 2;
        double r = 3 + random.nextDouble() * 10;
        signalSpot = owner.getLocation().add(Math.cos(ang) * r, 0, Math.sin(ang) * r);
        banned = null;
        focus = null;
        target = null;
    }

    public void uncloak() {
        if (!cloaked || milkTicks > 0) {
            return;
        }
        stripT = -1;
        milkTicks = 32;
        entity.getEquipment().setItemInMainHand(new ItemStack(Material.MILK_BUCKET));
    }

    private void tickOutfit() {
        EntityEquipment eq = entity.getEquipment();
        if (stripT >= 0) {
            int t = stripT++;
            if (t == 0) {
                eq.setHelmet(null);
            } else if (t == 6) {
                eq.setChestplate(null);
            } else if (t == 12) {
                eq.setLeggings(null);
            } else if (t == 18) {
                eq.setBoots(null);
            } else if (t == 24) {
                eq.setItemInOffHand(null);
                eq.setItemInMainHand(null);
            } else if (t == 30) {
                entity.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 20 * 3600, 0, false, false));
                stripT = -1;
            }
            if (t % 6 == 0 && t <= 24) {
                entity.getWorld().playSound(entity.getLocation(), "item.armor.equip_generic", SoundCategory.NEUTRAL, 1f, 1f);
            }
        }
        if (dressT >= 0) {
            int t = dressT++;
            if (t == 0) {
                eq.setHelmet(helmet);
            } else if (t == 6) {
                eq.setChestplate(chestplate);
            } else if (t == 12) {
                eq.setLeggings(leggings);
            } else if (t == 18) {
                eq.setBoots(boots);
            } else if (t == 24) {
                eq.setItemInOffHand(shield.clone());
                eq.setItemInMainHand(weapon);
                dressT = -1;
            }
            if (t % 6 == 0 && t <= 24) {
                entity.getWorld().playSound(entity.getLocation(), "item.armor.equip_generic", SoundCategory.NEUTRAL, 1f, 1f);
            }
        }
    }

    @Override
    protected boolean idleBehavior() {
        tickOutfit();
        Player owner = Bukkit.getPlayer(summoner);
        if (owner == null || !owner.isOnline() || owner.getWorld() != entity.getWorld()) {
            return false;
        }
        if (cloaked && entity.getTicksLived() % 4 == 0) {
            entity.getWorld().spawnParticle(Particle.CLOUD, entity.getLocation().add(0, 1, 0), 3, 0.3, 0.5, 0.3, 0.01);
        }
        if (milkTicks > 0) {
            holdStill();
            milkTicks--;
            if (milkTicks % 6 == 0) {
                entity.getWorld().playSound(entity.getLocation(), "entity.generic.drink", SoundCategory.NEUTRAL, 1f, 1f);
            }
            if (milkTicks == 0) {
                entity.removePotionEffect(PotionEffectType.INVISIBILITY);
                cloaked = false;
                signalSpot = null;
                dressT = 0;
            }
            return true;
        }
        Location pos = entity.getLocation();
        Location ol = owner.getLocation();
        double d = pos.distance(ol);
        if (d > 100) {
            entity.teleport(ol.clone().add(ol.getDirection().setY(0).multiply(-3)));
            return true;
        }
        if (cloaked && signalSpot != null) {
            if (pos.distance(signalSpot) > 1.5) {
                moveTo(signalSpot, 0.3);
            } else {
                wander();
            }
            return true;
        }
        if (d > 30) {
            returning = true;
        } else if (d < 12) {
            returning = false;
        }
        if (returning) {
            Vector dir = new Vector(ol.getX() - pos.getX(), 0, ol.getZ() - pos.getZ());
            if (dir.lengthSquared() > 1e-4) {
                dir.normalize();
            }
            dir = heading(dir, owner);
            Vector sep = manager.separation(this);
            Vector v = entity.getVelocity();
            v.setX(dir.getX() * 0.34 + sep.getX()).setZ(dir.getZ() * 0.34 + sep.getZ());
            if (entity.isOnGround() && blocked(dir)) {
                v.setY(0.42);
            }
            if (entity.isInWater()) {
                v.setY(Math.max(v.getY(), 0.12));
            }
            entity.setVelocity(v);
            lookAlong(dir);
        } else {
            wander();
        }
        return true;
    }

    private void moveTo(Location goal, double sp) {
        Location pos = entity.getLocation();
        Vector d = new Vector(goal.getX() - pos.getX(), 0, goal.getZ() - pos.getZ());
        double len = d.length();
        if (len < 1e-3) {
            return;
        }
        d.multiply(1.0 / len);
        Vector sep = manager.separation(this);
        Vector v = entity.getVelocity();
        v.setX(d.getX() * sp + sep.getX()).setZ(d.getZ() * sp + sep.getZ());
        if (entity.isOnGround() && blocked(d)) {
            v.setY(0.42);
        }
        if (entity.isInWater()) {
            v.setY(Math.max(v.getY(), 0.12));
        }
        entity.setVelocity(v);
        lookAlong(d);
    }

    private void wander() {
        if (--wanderT <= 0) {
            wanderT = 30 + random.nextInt(70);
            if (random.nextInt(4) == 0) {
                wanderDir = new Vector(0, 0, 0);
            } else {
                double a = random.nextDouble() * Math.PI * 2;
                wanderDir = new Vector(Math.cos(a), 0, Math.sin(a));
            }
        }
        Vector sep = manager.separation(this);
        Vector v = entity.getVelocity();
        v.setX(wanderDir.getX() * 0.1 + sep.getX()).setZ(wanderDir.getZ() * 0.1 + sep.getZ());
        if (wanderDir.lengthSquared() > 0) {
            if (entity.isOnGround() && blocked(wanderDir)) {
                v.setY(0.42);
            }
            lookAlong(wanderDir);
        }
        if (entity.isInWater()) {
            v.setY(Math.max(v.getY(), 0.12));
        }
        entity.setVelocity(v);
    }
}
